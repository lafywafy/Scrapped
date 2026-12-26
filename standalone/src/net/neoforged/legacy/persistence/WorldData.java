// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.legacy.persistence;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;
import java.util.zip.CRC32;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

/**
 * Level data for the owning server thread. Hold the returned stores only while that level is
 * active. Values are written on normal vanilla saves and keyed by dimension and namespaced ID.
 */
public final class WorldData {
    private static final Map<Object,WorldData> LEVELS = new WeakHashMap<>();
    private static final Pattern ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    private static final int MAGIC = 0x4E463801;
    private static final int LIMIT = 8 * 1024 * 1024;
    private static final int MAX_ENTRIES = 16384;
    private final Path path;
    private final int dimension;
    private final Map<String,Object> entries = new TreeMap<>();

    private WorldData(Path path, int dimension) {
        this.path = path;
        this.dimension = dimension;
    }

    /** Called by the server world constructor. */
    public static synchronized void load(Object level, File root, int dimension) {
        Objects.requireNonNull(level);
        Path path = root.toPath().resolve("data").resolve("neoforge18-" + dimension + ".dat");
        WorldData data = new WorldData(path, dimension);
        try {
            if (!Files.notExists(path)) data.read();
        } catch (IOException | IllegalArgumentException error) {
            throw new IllegalStateException("Cannot load " + path + ". Original file preserved.", error);
        }
        LEVELS.put(level, data);
    }

    public static synchronized WorldData of(Object level) {
        WorldData data = LEVELS.get(level);
        if (data == null) throw new IllegalArgumentException("Expected a loaded server level");
        return data;
    }

    /** Called only after vanilla has successfully saved the level. */
    public static void save(Object level) {
        WorldData data = of(level);
        if (data.entries.isEmpty()) return;
        try {
            data.write();
        } catch (IOException error) {
            throw new UncheckedIOException("Cannot save " + data.path, error);
        }
    }

    public int dimension() { return dimension; }

    private <T> T lookup(String key, Class<T> type) {
        if (key == null || key.length() > 255 || !ID.matcher(key).matches())
            throw new IllegalArgumentException("Expected namespace:path");
        Object stored = entries.get(key);
        if (stored != null && !type.isInstance(stored))
            throw new IllegalArgumentException("Incompatible type for " + key);
        return type.cast(stored);
    }

    private void store(String key, Object value) {
        if (entries.size() >= MAX_ENTRIES && !entries.containsKey(key))
            throw new IllegalStateException("Too many world data keys");
        entries.put(key, value);
    }

    public String get(String key, String fallback) {
        String value = lookup(key, String.class);
        return value == null ? fallback : value;
    }

    public void put(String key, String value) {
        lookup(key, String.class);
        if (value == null || value.length() > 16384) throw new IllegalArgumentException("Invalid string");
        store(key, value);
    }

    public EnergyStorage energy(String key, int capacity, int initial) {
        EnergyStorage battery = lookup(key, EnergyStorage.class);
        if (initial < 0 || initial > capacity) throw new IllegalArgumentException("Invalid initial charge");
        if (battery == null) {
            battery = new EnergyStorage(capacity, capacity, capacity, initial);
            store(key, battery);
        }
        if (battery.getMaxEnergyStored() != capacity) throw new IllegalArgumentException("Capacity changed for " + key);
        return battery;
    }

    public FluidTank tank(String key, int capacity, FluidStack initial) {
        FluidTank tank = lookup(key, FluidTank.class);
        if (tank == null) {
            tank = new FluidTank(capacity);
            tank.setFluid(initial);
            store(key, tank);
        }
        if (tank.getCapacity() != capacity) throw new IllegalArgumentException("Capacity changed for " + key);
        return tank;
    }

    private void read() throws IOException {
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || Files.size(path) > LIMIT)
            throw new IOException("Unexpected file type or size");
        byte[] bytes = Files.readAllBytes(path);
        if (bytes.length < 16 || bytes.length > LIMIT) throw new IOException("Invalid size");
        CRC32 crc = new CRC32();
        crc.update(bytes, 0, bytes.length - 4);
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            if (in.readInt() != MAGIC || in.readInt() != dimension) throw new IOException("Wrong format or dimension");
            int count = in.readInt();
            if (count < 0 || count > MAX_ENTRIES) throw new IOException("Invalid entry count");
            for (int i = 0; i < count; ++i) {
                String key = in.readUTF();
                if (entries.containsKey(key)) throw new IOException("Duplicate world data key");
                switch (in.readUnsignedByte()) {
                    case 1: put(key, in.readUTF()); break;
                    case 2: energy(key, in.readInt(), in.readInt()); break;
                    case 3: tank(key, in.readInt(), new FluidStack(in.readUTF(), in.readInt())); break;
                    default: throw new IOException("Unrecognized world data type");
                }
            }
            if (in.readInt() != (int)crc.getValue() || in.read() != -1) throw new IOException("Corrupt world data");
        }
    }

    private synchronized void write() throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeInt(MAGIC);
            out.writeInt(dimension);
            out.writeInt(entries.size());
            for (Map.Entry<String,Object> entry : entries.entrySet()) {
                out.writeUTF(entry.getKey());
                Object value = entry.getValue();
                if (value instanceof String) {
                    out.writeByte(1);
                    out.writeUTF((String)value);
                } else if (value instanceof EnergyStorage) {
                    EnergyStorage energy = (EnergyStorage)value;
                    out.writeByte(2);
                    out.writeInt(energy.getMaxEnergyStored());
                    out.writeInt(energy.getEnergyStored());
                } else {
                    FluidTank tank = (FluidTank)value;
                    FluidStack contents = tank.getFluid();
                    out.writeByte(3);
                    out.writeInt(tank.getCapacity());
                    out.writeUTF(contents.getFluid().getId());
                    out.writeInt(contents.getAmount());
                }
                if (bytes.size() > LIMIT - 4) throw new IOException("World data exceeds size limit");
            }
            CRC32 crc = new CRC32();
            crc.update(bytes.toByteArray());
            out.writeInt((int)crc.getValue());
        }
        // A shutdown hook and the server thread can both request the last save.
        if (Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) && Files.size(path) == bytes.size()
                && Arrays.equals(Files.readAllBytes(path), bytes.toByteArray())) return;
        Files.createDirectories(path.getParent());
        Path tmp = Files.createTempFile(path.getParent(), "nf18-", ".tmp");
        try {
            try (FileOutputStream stream = new FileOutputStream(tmp.toFile())) {
                bytes.writeTo(stream);
                stream.getFD().sync();
            }
            for (int attempt = 0; ; attempt++) {
                try {
                    Files.move(tmp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                    break;
                } catch (AccessDeniedException locked) {
                    if (attempt == 4) throw locked;
                    try { Thread.sleep(25L << attempt); }
                    catch (InterruptedException stopped) {
                        Thread.currentThread().interrupt();
                        throw new IOException("World save interrupted", stopped);
                    }
                }
            }
        } finally {
            Files.deleteIfExists(tmp);
        }
    }
}
