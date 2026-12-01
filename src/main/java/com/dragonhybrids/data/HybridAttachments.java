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

    private HybridAttachments() {}
}
