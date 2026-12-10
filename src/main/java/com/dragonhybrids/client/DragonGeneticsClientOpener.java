package com.dragonhybrids.client;

import com.dragonhybrids.client.screen.DragonGeneticsScreen;
import com.dragonhybrids.network.OpenDragonGeneticsScreenPayload;
import net.minecraft.client.Minecraft;

public final class DragonGeneticsClientOpener {
    private DragonGeneticsClientOpener() {}

    public static void open(OpenDragonGeneticsScreenPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null) {
            mc.setScreen(new DragonGeneticsScreen(payload));
        }
    }
}