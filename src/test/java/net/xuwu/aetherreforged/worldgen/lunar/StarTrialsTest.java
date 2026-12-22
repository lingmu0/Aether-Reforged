package net.xuwu.aetherreforged.worldgen.lunar;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.client.vfx.StarLightMesh;
import java.util.UUID;

/** Exercise disk format and the same geometry emitter used in both render stages, without loading a world. */
public final class StarTrialsTest {
    private static void require(boolean value, String why) {
        if (!value) throw new AssertionError(why);
    }

    private static void verifyRiftCycle() {
        var slot = new LunarExpanseManager.EncounterState();
        require(!slot.closeOnReturn() && !slot.closed, "An unfinished encounter cannot seal the entrance");
        slot.built = slot.defeated = slot.rewardsPlaced = true;
        slot.collapseStart = 9_876_543_210L;
        slot.impactZ = 12.5;
        require(slot.closeOnReturn() && slot.closeOnReturn(), "All teammates must be able to return");
        CompoundTag saved = new CompoundTag();
        slot.saveEncounter(saved);
        var won = new LunarExpanseManager.EncounterState();
        won.loadEncounter(saved);
        require(won.closed && won.defeated && won.rewardsPlaced && won.collapseStart == slot.collapseStart
                && won.impactZ == 12.5, "Rift reopened on reload");
        won.resetEncounter();
        CompoundTag next = new CompoundTag();
        won.saveEncounter(next);
        var reset = new LunarExpanseManager.EncounterState();
        reset.loadEncounter(next);
        require(!reset.closed && !reset.defeated && !reset.rewardsPlaced && !reset.built && reset.collapseStart < 0
                && reset.needsEntityPurge && reset.bossUuid == null, "Rematch retained a previous collapse");
        saved.remove("RiftClosed");
        var legacy = new LunarExpanseManager.EncounterState();
        legacy.loadEncounter(saved);
        require(!legacy.closed && legacy.rewardsPlaced, "Legacy players must be able to collect their loot");
    }

    private static void verifyFoundry(BlockPos origin) {
        StarCircuit before = StarCircuit.SEALED;
        require(before.checkFurnaces(origin, p -> true) == before, "Powered before the kill");
        StarCircuit waiting = before.defeated(2);
        var furnaces = StarCircuit.FURNACES.stream().map(origin::offset).toList();
        for (BlockPos cold : furnaces) {
            require(waiting.checkFurnaces(origin, p -> !p.equals(cold)) == waiting, "Partial heat accumulated");
        }
        var saved = StarTrials.writeView(waiting);
        require(StarTrials.readView(saved).needsPower(), "Reload bypassed the furnace puzzle");
        saved.remove("ForgePowered");
        require(StarTrials.readView(saved).active() == 2, "Old saves lost an unlocked foundry");
        StarCircuit lit = waiting.checkFurnaces(origin, furnaces::contains);
        require(lit.active() == 2 && !lit.open(), "Wrong node activated");
        StarCircuit restored = StarTrials.readView(StarTrials.writeView(lit));
        require(restored.checkFurnaces(origin, p -> false).active() == 2, "Cold furnaces relocked east");
        StarCircuit last = new StarCircuit(0, 1023, true, 0, 0, false);
        require(!last.open() && last.checkFurnaces(origin, furnaces::contains).open(), "Last node did not lift dome");
    }

    public static void verify() {
        BlockPos center = new BlockPos(-1024, 145, 512);
        for (BlockPos node : StarCircuit.NODES) {
            require(DiamondAdvancements.inside(center, center.offset(node)), "Trial participant outside dungeon");
        }
        require(!DiamondAdvancements.inside(center, center.offset(512, 0, 0))
                && !DiamondAdvancements.inside(center, center.below(100)), "Trial credit leaked to another area");
        verifyRiftCycle();
        verifyFoundry(center);
        var aether = ResourceLocation.parse("aether:the_aether");
        var overworld = ResourceLocation.parse("minecraft:overworld");
        require(AetherTimeHelper.dayFraction(aether, 18000) == .25
                && AetherTimeHelper.dayFraction(aether, 54000) == .75
                && AetherTimeHelper.dayFraction(aether, -18000) == .75
                && AetherTimeHelper.dayFraction(overworld, 18000) == .75, "Wrong day length");
        require(!AetherTimeHelper.isNightFraction(AetherTimeHelper.dayFraction(aether, 37439))
                && AetherTimeHelper.isNightFraction(AetherTimeHelper.dayFraction(aether, 37440))
                && !AetherTimeHelper.isNightFraction(AetherTimeHelper.dayFraction(aether, 69841)),
                "Daylight dome opens or closes at the wrong time");

        StarCircuit mid = StarCircuit.SEALED.defeated(0).defeated(1).turn(0).startPool().defeated(3).guide(500);
        CompoundTag tag = new CompoundTag();
        ListTag cities = new ListTag();
        UUID mob = UUID.randomUUID();
        for (int i=0; i<2; i++) {
            CompoundTag city = StarTrials.writeView(i==0 ? mid : StarCircuit.LEGACY_OPEN);
            city.putLong("Origin", new BlockPos(-213+i*510,94,-173).asLong());
            if (i==0) {
                city.putUUID("Guard4",mob);
                city.putLong("WaveAt",127);
                city.putLongArray("PendingUnlock", new long[]{-1L, 4294967296L});
            }
            cities.add(city);
        }
        tag.put("Cities",cities);
        ListTag restored=StarTrials.load(tag).save(new CompoundTag()).getList("Cities",Tag.TAG_COMPOUND);
        require(restored.size()==2, "Cities merged after reload");
        for (Tag entry : restored) {
            CompoundTag node=(CompoundTag)entry;
            if (BlockPos.of(node.getLong("Origin")).getX()<0) {
                require(mid.equals(StarTrials.readView(node)) && node.getUUID("Guard4").equals(mob)
                        && node.getLong("WaveAt")==127, "Trial progress lost on reload");
                require(java.util.Arrays.equals(node.getLongArray("PendingUnlock"), new long[]{-1L, 4294967296L}),
                        "Unloaded city chunks lost their pending unlock on restart");
            } else {
                require(StarTrials.readView(node).open(),"Previously open gate relocked");
                require(!node.contains("PendingUnlock"), "Unlock state leaked across cities");
            }
        }
        int solutions=0;
        for (int mirrors=0;mirrors<256;mirrors++) {
            StarCircuit c=new StarCircuit(mirrors,1023,true,0,0,true);
            if (c.open()) solutions++;
            else for (int i=0;i<4;i++)
                require((c.turn(i).mirrors() & ~(3<<(i*2)))==(mirrors & ~(3<<(i*2))),"Wrong mirror turned");
        }
        require(solutions==1,"Ambiguous solution");
        int peak=0;
        for (Vec3 eye : new Vec3[]{new Vec3(0.5,31.72,64.5), new Vec3(-56,14,-17),
                new Vec3(54,16,-3),new Vec3(36,95,102)}) {
            for (int tick=0;tick<80;tick++) {
                Probe p=new Probe(eye,200+tick);
                p.city(tick<10 ? StarCircuit.SEALED.guide(260) : tick<20 ? mid : StarCircuit.LEGACY_OPEN.unlock(220));
                if (tick%8==0) p.dome(1);
                p.guardian(new Vec3(56,13,-5),true,false,tick%3==0,new Vec3(0,0,1),
                        new Vec3(56,14,-5),new Vec3(60,13,2),244);
                require(p.count%4==0 && p.count>0,"Partial light ribbon");
                peak=Math.max(peak,p.count/4);
            }
        }
        require(peak<=8000,"Unexpected vertex growth");
        System.out.println("Star trials verified: isolated saves, 256 mirror states, light mesh peak "+peak+" quads");
    }

    private static class Probe extends StarLightMesh {
        int count;
        Probe(Vec3 eye, double time) { super(eye,time); }
        protected void vertex(Vec3 p, int rgb, float alpha) {
            require(Double.isFinite(p.lengthSqr()) && alpha>=0 && alpha<=1,"Invalid light vertex");
            count++;
        }
    }
}
