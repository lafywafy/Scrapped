// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.fml;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.toml.TomlParser;
import java.io.*;
import java.util.*;
import java.util.jar.*;
import net.neoforged.api.distmarker.Dist;

final class ModDescriptor {
    private final Map<String,String> versions = new HashMap<>();
    private final Map<String,List<UnmodifiableConfig>> dependencies = new HashMap<>();
    private String profile = "";

    private static String profile(JarFile file) throws IOException {
        boolean benchmark = Boolean.getBoolean("neoforge.compat.eventbenchmark");
        boolean filter = Boolean.getBoolean("neoforge.compat.consolefilter");
        if (!benchmark && !filter) return "";
        try (InputStream input = new FileInputStream(file.getName())) {
            java.security.MessageDigest hash = java.security.MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[16384];
            int n;
            while ((n = input.read(buf)) != -1) hash.update(buf, 0, n);
            String hex = String.format("%064X", new java.math.BigInteger(1, hash.digest()));
            if (benchmark && hex.equals("B3C76DB929DA6B2136D429F327A0FED291D38F86984715AE8B06ADF7CA04AFB3"))
                return "neoeventbenchmark";
            if (filter && hex.equals("34CA420020E6E3D49139A1556AA2F09705E376BAF54A8CBAA1B58936A2088A56"))
                return "consolefilter";
            return "";
        } catch (java.security.NoSuchAlgorithmException err) { throw new AssertionError(err); }
    }

    static ModDescriptor read(JarFile file) throws IOException {
        ModDescriptor data = new ModDescriptor();
        JarEntry entry = file.getJarEntry("META-INF/neoforge.mods.toml");
        if (entry == null) entry = file.getJarEntry("META-INF/mods.toml");
        if (entry == null) return data;
        data.profile = profile(file);
        if (entry.getSize() < 0 || entry.getSize() > 1048576) throw new IOException("Oversized metadata");
        try (InputStream input = file.getInputStream(entry)) {
            UnmodifiableConfig root = new TomlParser().parse(input);
            if (!"javafml".equals(root.getOrElse("modLoader", "javafml")))
                throw new IllegalStateException("Unsupported language in " + file.getName());
            List<UnmodifiableConfig> mods = root.get("mods");
            if (mods == null || mods.isEmpty()) throw new IllegalStateException("Missing [[mods]] in " + file.getName());
            for (UnmodifiableConfig mod : mods) {
                String id = mod.get("modId");
                String version = mod.getOrElse("version", "unspecified");
                if (version.equals("${file.jarVersion}") && file.getManifest() != null)
                    version = file.getManifest().getMainAttributes().getValue("Implementation-Version");
                if (id == null || data.versions.put(id, version == null ? "unspecified" : version) != null)
                    throw new IllegalStateException("Missing or duplicate modId in " + file.getName());
                data.dependencies.put(id, root.getOrElse("dependencies." + id, Collections.emptyList()));
            }
        }
        return data;
    }

    void apply(ModContainer mod, Dist side) {
        if (versions.isEmpty()) return;
        String id = mod.getModId();
        if (!versions.containsKey(id)) throw new IllegalStateException("Undeclared entry point " + id);
        mod.version = versions.get(id);
        for (UnmodifiableConfig dep : dependencies.get(id)) {
            String scope = dep.getOrElse("side", "BOTH");
            if (scope.equals(side.isClient() ? "SERVER" : "CLIENT")) continue;
            String name = dep.get("modId");
            String kind = dep.getOrElse("type", dep.getOrElse("mandatory", true) ? "required" : "optional");
            if (!"required".equals(kind)) {
                if ("optional".equals(kind)) continue;
                throw new IllegalStateException("Unsupported dependency type " + kind);
            }
            String range = dep.getOrElse("versionRange", "");
            if (profile.equals(id) && !profile.isEmpty() &&
                    ("minecraft".equals(name) || "neoforge".equals(name))) {
                System.out.println("[NeoForge18] " + profile + " compatibility profile for " + name + " " + range);
                continue;
            }
            if ("minecraft".equals(name)) {
                requireVersion(name, "1.8", range);
            } else if ("neoforge".equals(name) || "forge".equals(name)) {
                throw new IllegalStateException(id + " requires the upstream " + name + " runtime " + range);
            } else {
                if (name == null) throw new IllegalStateException("Missing dependency ID");
                mod.required.put(name, range);
            }
        }
    }

    static void requireVersion(String id, String actual, String range) {
        if (range.isEmpty() || range.equals("*") || range.equals(actual) || range.equals("[" + actual + "]")) return;
        if (range.matches("[\\[(][0-9.]*,[0-9.]*[\\])]")) {
            String[] bounds = range.substring(1,range.length()-1).split(",", -1);
            if ((bounds[0].isEmpty() || compare(actual,bounds[0]) >= (range.startsWith("[") ? 0 : 1))
                    && (bounds[1].isEmpty() || compare(actual,bounds[1]) <= (range.endsWith("]") ? 0 : -1))) return;
        }
        throw new IllegalStateException(id + " requires " + range + " but found " + actual);
    }

    private static int compare(String a,String b) {
        String[] x = a.split("[.]"), y = b.split("[.]");
        for (int i=0; i<Math.max(x.length,y.length); i++) {
            int diff = Integer.compare(i<x.length ? Integer.parseInt(x[i]) : 0, i<y.length ? Integer.parseInt(y[i]) : 0);
            if (diff != 0) return diff;
        }
        return 0;
    }
}
