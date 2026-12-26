// SPDX-License-Identifier: LGPL-2.1-only
import net.neoforged.neoforge.energy.*;
import net.neoforged.neoforge.capabilities.Capability;

public final class EnergyTest {
    public static void main(String[] args) {
        EnergyStorage source = new EnergyStorage(100, 0, 20, 200);
        EnergyStorage sink = new EnergyStorage(30, 12, 0);
        assert !source.canReceive() && !sink.canExtract();
        assert source.getEnergyStored() == 100 && source.getMaxEnergyStored() == 100;
        assert source.extractEnergy(40, true) == 20;
        assert source.transferTo(sink, 50, true) == 12;
        assert source.getEnergyStored() == 100 && sink.getEnergyStored() == 0;
        assert source.transferTo(sink, 50, false) == 12;
        assert source.transferTo(sink, 50, false) == 12;
        assert source.transferTo(sink, 50, false) == 6;
        assert source.transferTo(sink, 1, false) == 0;
        assert sink.extractEnergy(5, false) == 0;
        assert source.getEnergyStored() + sink.getEnergyStored() == 100;
        EnergyStorage big = new EnergyStorage(Integer.MAX_VALUE);
        assert big.receiveEnergy(Integer.MAX_VALUE, false) == Integer.MAX_VALUE;
        assert big.receiveEnergy(1, false) == 0;
        assert big.extractEnergy(Integer.MIN_VALUE, false) == 0;
        assert big.transferTo(big, 1, false) == 0;
        assert big.extractEnergy(Integer.MAX_VALUE, false) == Integer.MAX_VALUE;
        assert big.receiveEnergy(-2, false) == 0;
        try {
            new EnergyStorage(10, -1);
            throw new AssertionError();
        } catch (IllegalArgumentException expected) { }
        Capability.Registration reg = IEnergyStorage.CAPABILITY.registerItem(EnergyStorage.class, (s, ctx) -> s);
        assert IEnergyStorage.CAPABILITY.getItem(source, null).get() == source;
        reg.close();
        assert !IEnergyStorage.CAPABILITY.getItem(source, null).isPresent();
        System.out.println("EnergyTest passed");
    }
}
