package net.xuwu.aetherreforged.core;

import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.event.AddPackFindersEvent;
import net.xuwu.aetherreforged.AetherReforged;

import java.nio.file.Files;

/** Read once before the first server pack discovery, including dedicated servers. */
public enum DungeonOptions {
    BRONZE("bronze", "青铜地牢"), SILVER("silver", "白银地牢"), GOLD("gold", "黄金地牢");

    private final String key;
    private final String title;
    private boolean enabled = true;

    DungeonOptions(String key, String title) {
        this.key = key;
        this.title = title;
    }

    public boolean enabled() {
        return enabled;
    }

    public static void init(IEventBus bus) {
        read(FMLPaths.CONFIGDIR.get().resolve("aether_reforged-dungeons.toml"));
        bus.addListener(DungeonOptions::addPacks);
    }

    static void read(java.nio.file.Path path) {
        try (var config = CommentedFileConfig.builder(path).sync().preserveInsertionOrder().build()) {
            if (Files.exists(path)) config.load();
            boolean changed = false;
            for (var dungeon : values()) {
                if (!config.contains(dungeon.key)) {
                    config.set(dungeon.key, true);
                    config.setComment(dungeon.key, " " + dungeon.title
                            + "结构与首领重做，修改后重启。 Override structure and boss in new dungeons. Restart required.");
                    changed = true;
                }
                Object value = config.get(dungeon.key);
                if (!(value instanceof Boolean flag)) {
                    throw new IllegalArgumentException(path + " / " + dungeon.key + " must be true or false");
                }
                dungeon.enabled = flag;
            }
            if (changed) config.save();
        }
    }

    private static void addPacks(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.SERVER_DATA) return;
        for (var dungeon : values()) {
            if (!dungeon.enabled) continue;
            String directory = "dungeons/" + dungeon.key;
            Component title = Component.literal("Aether Reforged / " + dungeon.key);
            var path = net.minecraftforge.fml.ModList.get().getModFileById(AetherReforged.MOD_ID)
                    .getFile().findResource(directory);
            event.addRepositorySource(consumer -> {
                Pack pack = Pack.readMetaAndCreate("mod/aether_reforged/" + directory, title, true,
                        id -> new net.minecraft.server.packs.PathPackResources(id, path, true),
                        PackType.SERVER_DATA, Pack.Position.TOP, PackSource.BUILT_IN);
                if (pack != null) consumer.accept(pack);
            });
        }
    }
}
