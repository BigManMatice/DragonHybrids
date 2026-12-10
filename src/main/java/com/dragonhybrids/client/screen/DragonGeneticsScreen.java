package com.dragonhybrids.client.screen;

import com.dragonhybrids.client.ClientDragonStageCache;
import com.dragonhybrids.data.DragonGeneticsData;
import com.dragonhybrids.network.OpenDragonGeneticsScreenPayload;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.List;

public class DragonGeneticsScreen extends Screen {
    private static final int PANEL_W = 356;
    private static final int PANEL_H = 234;

    private final OpenDragonGeneticsScreenPayload data;
    private final List<HoverRegion> hoverRegions = new ArrayList<>();
    private int leftPos;
    private int topPos;

    private record HoverRegion(int x1, int y1, int x2, int y2, List<Component> lines) {
        boolean contains(int mx, int my) {
            return mx >= x1 && mx <= x2 && my >= y1 && my <= y2;
        }
    }

    public DragonGeneticsScreen(OpenDragonGeneticsScreenPayload data) {
        super(Component.literal("Dragon Genetic Analysis"));
        this.data = data;
    }

    @Override
    protected void init() {
        super.init();
        this.leftPos = (this.width - PANEL_W) / 2;
        this.topPos = (this.height - PANEL_H) / 2;

        this.addRenderableWidget(Button.builder(Component.literal("Close"), btn -> this.onClose())
                .bounds(this.leftPos + PANEL_W - 60, this.topPos + PANEL_H - 22, 52, 16)
                .build());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void renderBlurredBackground(float partialTick) {
        // Disabled so Minecraft 1.21 never blurs the genetics panel
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.hoverRegions.clear();

        // Darken world slightly without blur, then draw crisp frame BEFORE widgets so Close button renders cleanly on top
        g.fill(0, 0, this.width, this.height, 0x88080A0F);

        int x = this.leftPos;
        int y = this.topPos;
        DragonGeneticsData genes = data.genetics();
        int speciesAccent = 0xFF000000 | (data.tintRgb() & 0xFFFFFF);

        // 1. OUTER FRAME
        g.fill(x - 2, y - 2, x + PANEL_W + 2, y + PANEL_H + 2, 0xFF0B0E14);
        g.fill(x, y, x + PANEL_W, y + PANEL_H, 0xF5121620);
        g.renderOutline(x - 1, y - 1, PANEL_W + 2, PANEL_H + 2, 0xFFD4A84B);
        g.renderOutline(x, y, PANEL_W, PANEL_H, 0xFF283244);

        // 2. HEADER BAR
        g.fill(x + 1, y + 1, x + PANEL_W - 1, y + 34, 0xFF1A202D);
        g.fill(x + 1, y + 1, x + 5, y + 34, speciesAccent);
        g.hLine(x + 1, x + PANEL_W - 2, y + 34, 0xFF3A465E);

        // Top-Right Bloodline Grade & Generation Pill (compute width first so species pill never collides/overflows)
        String grade = genes.bloodlineGrade();
        int gradeColor = gradeColor(grade);
        String gradeBadge = "GEN " + genes.generation() + " [" + grade + " \u2022 " + genes.overallScore() + "%]";
        int badgeW = this.font.width(gradeBadge) + 6;
        int badgeX = x + PANEL_W - badgeW - 8;
        drawPill(g, badgeX, y + 5, gradeBadge, 0xFF0E121A, gradeColor);
        addHover(badgeX, y + 5, badgeX + badgeW, y + 15, List.of(
                Component.literal("Bloodline Grade: " + grade + " (" + genes.overallScore() + "%)").withColor(gradeColor),
                Component.literal("Generation " + genes.generation()).withStyle(ChatFormatting.GRAY)
        ));

        // Name + Compact Visual Badges (Gender, Species Type) bounded before gradeBadge
        boolean isFemale = data.gender() != null && data.gender().toLowerCase().contains("f");
        String genderText = isFemale ? "\u2640 FEMALE" : "\u2642 MALE";
        int genderW = this.font.width(genderText) + 6;

        int maxNameW = Math.max(48, badgeX - (x + 10) - genderW - 58);
        String fullName = data.displayName() != null ? data.displayName() : "Dragon";
        String shownName = trimToWidth(fullName, maxNameW);
        g.drawString(this.font, shownName, x + 10, y + 6, 0xFFFFE082, true);
        if (!shownName.equals(fullName)) {
            addHover(x + 10, y + 5, x + 10 + this.font.width(shownName), y + 15, List.of(
                    Component.literal(fullName).withStyle(ChatFormatting.GOLD)
            ));
        }

        int chipX = x + 14 + this.font.width(shownName);
        chipX = drawPill(g, chipX, y + 5, genderText,
                isFemale ? 0xFF4A2038 : 0xFF1B3A5C, isFemale ? 0xFFFF8CC6 : 0xFF7CC4FF) + 4;

        String fullSpeciesLabel = data.speciesLabel() != null ? data.speciesLabel() : "Unknown";
        int availSpeciesW = badgeX - chipX - 4;
        if (availSpeciesW > 18) {
            String shownSpecies = trimToWidth(fullSpeciesLabel, availSpeciesW - 6);
            int pillEndX = drawPill(g, chipX, y + 5, shownSpecies, 0xFF232C3D, 0xFFD0D8E8);
            addHover(chipX, y + 5, pillEndX, y + 15, List.of(
                    Component.literal("Species Lineage").withStyle(ChatFormatting.GRAY),
                    Component.literal(fullSpeciesLabel).withStyle(ChatFormatting.YELLOW)
            ));
        }

        // Second Header Row: Stage I-V Pips + Bond + Inbreeding Status
        int row2Y = y + 20;
        int stage = resolveStage();
        g.drawString(this.font, "STAGE", x + 10, row2Y, 0xFF8E9BB0, false);
        int pipX = x + 42;
        for (int s = 1; s <= 5; s++) {
            boolean active = s <= stage;
            g.fill(pipX, row2Y, pipX + 11, row2Y + 7, active ? stageColor(s) : 0xFF232B3A);
            g.renderOutline(pipX, row2Y, 11, 7, active ? 0xAAFFFFFF : 0xFF354156);
            pipX += 13;
        }
        String roman = switch (stage) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            default -> "V";
        };
        g.drawString(this.font, roman, pipX + 2, row2Y, stageColor(stage), true);

        int bondX = pipX + 18;
        bondX = drawPill(g, bondX, row2Y - 1, "BOND " + data.bondLevel(), 0xFF1E2D3D, 0xFF7FDBFF) + 4;

        boolean inbred = genes.inbreedingCoeff() > 0.01f;
        String healthTag = inbred ? String.format("INBRED %.0f%%", genes.inbreedingCoeff() * 100f) : "OUTBRED";
        drawPill(g, bondX, row2Y - 1, healthTag, inbred ? 0xFF4F1F24 : 0xFF1A422B, inbred ? 0xFFFF7B7B : 0xFF69F0AE);

        String scaleTag = String.format("SCALE %.2fx", data.scale());
        g.drawString(this.font, scaleTag, x + PANEL_W - this.font.width(scaleTag) - 8, row2Y, 0xFFB0BEC5, false);

        // 3. LEFT COLUMN: 6 SEGMENTED 10-BLOCK POLYGENIC METERS
        int leftColX = x + 8;
        int leftColW = 182;
        int bodyY = y + 39;
        drawCardFrame(g, leftColX, bodyY, leftColW, 168, "POLYGENIC STAT BLOCKS", 0xFF64B5F6);

        int stepY = 25;
        int sy = bodyY + 15;

        drawBlockStat(g, leftColX + 6, sy, leftColW - 12,
                "VITALITY", String.format("%.0f/%.0f", data.currentHp(), data.maxHp()),
                genes.hpScore(), genes.hpA(), genes.hpB(), 0xFF4ADE80);

        drawBlockStat(g, leftColX + 6, sy + stepY, leftColW - 12,
                "BITE", String.format("%.1f DMG", data.biteDamage()),
                genes.biteScore(), genes.biteA(), genes.biteB(), 0xFFFB7185);

        drawBlockStat(g, leftColX + 6, sy + stepY * 2, leftColW - 12,
                "BREATH", String.format("%.2fx", genes.firePowerMultiplier()),
                genes.fireScore(), genes.fireA(), genes.fireB(), 0xFFFBBF24);

        String armorVal = String.format("%.0f ARM | %.0f TGH", data.totalArmor(), data.armorToughness());
        drawBlockStat(g, leftColX + 6, sy + stepY * 3, leftColW - 12,
                data.wearingDragonArmor() ? "ARMOR+" : "ARMOR", armorVal,
                genes.armorScore(), genes.armorA(), genes.armorB(), 0xFF60A5FA);

        drawBlockStat(g, leftColX + 6, sy + stepY * 4, leftColW - 12,
                "MOBILITY", String.format("%+.0f%%", genes.speedBonusRatio() * 100.0),
                genes.speedScore(), genes.speedA(), genes.speedB(), 0xFF2DD4BF);

        drawBlockStat(g, leftColX + 6, sy + stepY * 5, leftColW - 12,
                "STAMINA", String.format("%+.0f%%", genes.staminaBonusRatio() * 100.0),
                genes.staminaScore(), genes.staminaA(), genes.staminaB(), 0xFFC084FC);

        // 4. RIGHT COLUMN: DOMINANT vs RECESSIVE GENETIC CARDS
        int rightColX = leftColX + leftColW + 6;
        int rightColW = PANEL_W - 16 - leftColW - 6;

        // Card A: Dominant Expressed Traits
        drawCardFrame(g, rightColX, bodyY, rightColW, 64, "DOMINANT (EXPRESSED)", 0xFFFBBF24);
        int dy = bodyY + 15;
        dy = drawKeyVal(g, rightColX + 6, dy, rightColW - 12, "SPECIES", cleanLabel(data.speciesLabel()), 0xFFFFE082);
        dy = drawKeyVal(g, rightColX + 6, dy, rightColW - 12, "BREATH", cleanLabel(data.breathDesc()), 0xFFFB923C);
        drawKeyVal(g, rightColX + 6, dy, rightColW - 12, "ABILITY", cleanLabel(data.abilityDesc()), 0xFF38BDF8);

        // Card B: Morphology & Grafts
        int morphY = bodyY + 68;
        drawCardFrame(g, rightColX, morphY, rightColW, 38, "MORPHOLOGY", 0xFF2DD4BF);
        int my = morphY + 14;
        my = drawKeyVal(g, rightColX + 6, my, rightColW - 12, "BODY", cleanLabel(data.bodySpecies()), 0xFFA7F3D0);
        drawKeyVal(g, rightColX + 6, my, rightColW - 12, "TAIL", cleanLabel(data.tailSpecies()), 0xFF99F6E4);

        // Card C: Hidden Recessive Carrier Alleles
        int recY = morphY + 42;
        drawCardFrame(g, rightColX, recY, rightColW, 58, "RECESSIVE (CARRIERS)", 0xFFC084FC);
        int ry = recY + 14;
        ry = drawKeyVal(g, rightColX + 6, ry, rightColW - 12, "SPECIES", cleanLabel(data.recessiveSpeciesDesc()), 0xFFE9D5FF);
        ry = drawKeyVal(g, rightColX + 6, ry, rightColW - 12, "BREATH", cleanLabel(data.recessiveBreathDesc()), 0xFFC4B5FD);
        drawKeyVal(g, rightColX + 6, ry, rightColW - 12, "ABILITY", cleanLabel(data.recessiveAbilityDesc()), 0xFFA5B4FC);

        // 5. BOTTOM BAR: Lineage + Visual Legend + Close Button
        int footY = y + PANEL_H - 21;
        String fullLineage = cleanLabel(genes.motherName()) + " \u00D7 " + cleanLabel(genes.fatherName());
        int linEnd = drawPill(g, x + 8, footY + 2, "PARENTS: " + trimToWidth(fullLineage, 108), 0xFF1A2230, 0xFFCBD5E1);
        addHover(x + 8, footY + 2, linEnd, footY + 12, List.of(
                Component.literal("Parents").withStyle(ChatFormatting.GRAY),
                Component.literal(fullLineage).withStyle(ChatFormatting.WHITE)
        ));

        int legX = linEnd + 4;
        legX = drawPill(g, legX, footY + 2, "A=DOM", 0xFF3B2E14, 0xFFFCD34D) + 3;
        legX = drawPill(g, legX, footY + 2, "a=REC", 0xFF24213B, 0xFFC4B5FD) + 3;
        drawPill(g, legX, footY + 2, "\u25A0=10%", 0xFF1B2432, 0xFF94A3B8);

        // Render widgets (Close button) cleanly on top
        super.render(g, mouseX, mouseY, partialTick);

        // Render hover tooltip last so it appears above everything
        for (HoverRegion region : this.hoverRegions) {
            if (region.contains(mouseX, mouseY)) {
                g.renderComponentTooltip(this.font, region.lines(), mouseX, mouseY);
                break;
            }
        }
    }

    private void drawBlockStat(GuiGraphics g, int x, int y, int w, String label, String statValue,
                               int score, int domAllele, int recAllele, int blockColor) {
        g.drawString(this.font, label, x, y, 0xFFE2E8F0, false);
        int valX = x + this.font.width(label) + 4;
        g.drawString(this.font, statValue, valX, y, 0xFF94A3B8, false);

        String recStr = "a:" + recAllele;
        String domStr = "A:" + domAllele;
        int recW = this.font.width(recStr) + 6;
        int domW = this.font.width(domStr) + 6;
        int rx = x + w - recW;
        int dx = rx - 2 - domW;
        drawPill(g, dx, y - 1, domStr, 0xFF3B2E14, 0xFFFCD34D);
        drawPill(g, rx, y - 1, recStr, 0xFF24213B, 0xFFC4B5FD);

        int blockY = y + 10;
        int blocks = 10;
        int gap = 2;
        int blockW = (w - (gap * (blocks - 1))) / blocks;
        int blockH = 8;
        int filled = Mth.clamp(Math.round((score / 100.0f) * blocks), 0, blocks);

        int bx = x;
        for (int i = 0; i < blocks; i++) {
            boolean on = i < filled;
            g.fill(bx, blockY, bx + blockW, blockY + blockH, on ? blockColor : 0xFF1A202C);
            if (on) {
                g.hLine(bx, bx + blockW - 1, blockY, 0x55FFFFFF);
            }
            g.renderOutline(bx, blockY, blockW, blockH, on ? 0x44FFFFFF : 0xFF2D3748);
            bx += blockW + gap;
        }

        addHover(x, y - 1, x + w, blockY + blockH, List.of(
                Component.literal(label + " (" + score + "%)").withColor(blockColor),
                Component.literal("Value: " + statValue).withStyle(ChatFormatting.WHITE),
                Component.literal("Dominant (A): " + domAllele + " | Recessive (a): " + recAllele).withStyle(ChatFormatting.GRAY)
        ));
    }

    private void drawCardFrame(GuiGraphics g, int x, int y, int w, int h, String title, int accent) {
        g.fill(x, y, x + w, y + h, 0xDD0E121A);
        g.renderOutline(x, y, w, h, 0xFF293447);
        g.fill(x, y, x + w, y + 11, 0xFF192130);
        g.fill(x, y, x + 2, y + 11, accent);
        g.drawString(this.font, title, x + 5, y + 2, accent, false);
    }

    private int drawKeyVal(GuiGraphics g, int x, int y, int w, String key, String val, int valColor) {
        g.drawString(this.font, key, x, y, 0xFF7B8A9E, false);
        int keyW = this.font.width(key) + 6;
        String trimmed = trimToWidth(val, Math.max(20, w - keyW));
        g.drawString(this.font, trimmed, x + w - this.font.width(trimmed), y, valColor, false);

        addHover(x, y - 1, x + w, y + 9, List.of(
                Component.literal(key).withStyle(ChatFormatting.GRAY),
                Component.literal(val).withColor(valColor)
        ));
        return y + 12;
    }

    private int drawPill(GuiGraphics g, int x, int y, String text, int bg, int fg) {
        int w = this.font.width(text) + 6;
        g.fill(x, y, x + w, y + 10, bg);
        g.renderOutline(x, y, w, 10, 0x33FFFFFF);
        g.drawString(this.font, text, x + 3, y + 1, fg, false);
        return x + w;
    }

    private void addHover(int x1, int y1, int x2, int y2, List<Component> lines) {
        this.hoverRegions.add(new HoverRegion(x1, y1, x2, y2, lines));
    }

    private int resolveStage() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            for (Entity e : mc.level.entitiesForRendering()) {
                if (e instanceof DragonBase dragon && Math.abs(dragon.getMaxHealth() - data.maxHp()) < 0.5D
                        && dragon.getDisplayName().getString().equals(data.displayName())) {
                    return ClientDragonStageCache.getStage(dragon);
                }
            }
        }
        double maxHp = data.maxHp();
        if (maxHp <= 35.0D) return 1;
        if (maxHp <= 130.0D) return 2;
        if (maxHp <= 260.0D) return 3;
        if (maxHp <= 410.0D) return 4;
        return 5;
    }

    private static String cleanLabel(String raw) {
        if (raw == null || raw.isBlank()) return "None";
        String s = raw.replace("(Purebred)", "").replace("(Hybrid)", "").trim();
        return s.isEmpty() ? "None" : s;
    }

    private String trimToWidth(String text, int maxWidth) {
        if (this.font.width(text) <= maxWidth) return text;
        String ellipsis = "..";
        int target = Math.max(8, maxWidth - this.font.width(ellipsis));
        String s = text;
        while (!s.isEmpty() && this.font.width(s) > target) {
            s = s.substring(0, s.length() - 1);
        }
        return s + ellipsis;
    }

    private static int stageColor(int stage) {
        return switch (stage) {
            case 1 -> 0xFF38BDF8;
            case 2 -> 0xFF4ADE80;
            case 3 -> 0xFFFACC15;
            case 4 -> 0xFFFB923C;
            default -> 0xFFF43F5E;
        };
    }

    private static int gradeColor(String grade) {
        return switch (grade) {
            case "APEX" -> 0xFFFF5252;
            case "S+" -> 0xFFFFD740;
            case "S" -> 0xFFFFAB40;
            case "A" -> 0xFF69F0AE;
            case "B" -> 0xFF40C4FF;
            case "C" -> 0xFFB0BEC5;
            default -> 0xFF90A4AE;
        };
    }
}