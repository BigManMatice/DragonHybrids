package com.dragonhybrids.data;

import com.dragonhybrids.DragonHybridsMod;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class HybridAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, DragonHybridsMod.MOD_ID);

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<HybridData>> HYBRID_DATA =
            ATTACHMENT_TYPES.register("hybrid_data", () -> AttachmentType.builder(() -> HybridData.NONE)
                    .serialize(HybridData.CODEC)
                    .build());

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<DragonGeneticsData>> DRAGON_GENETICS =
            ATTACHMENT_TYPES.register("dragon_genetics", () -> AttachmentType.builder(() -> DragonGeneticsData.UNINITIALIZED)
                    .serialize(DragonGeneticsData.CODEC)
                    .build());

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<OreWatchlistData>> ORE_WATCHLIST =
            ATTACHMENT_TYPES.register("ore_watchlist", () -> AttachmentType.builder(() -> OreWatchlistData.EMPTY)
                    .serialize(OreWatchlistData.CODEC)
                    .copyOnDeath()
                    .build());

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<DragonArmorData>> DRAGON_ARMOR =
            ATTACHMENT_TYPES.register("dragon_armor", () -> AttachmentType.builder(() -> DragonArmorData.EMPTY)
                    .serialize(DragonArmorData.CODEC)
                    .build());

    private HybridAttachments() {}
}