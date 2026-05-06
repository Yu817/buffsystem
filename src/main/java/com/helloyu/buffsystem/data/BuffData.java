package com.helloyu.buffsystem.data;

import org.bukkit.Material;
import org.bukkit.potion.PotionEffectType;
import java.util.List;

public class BuffData {
    private final String id;
    private final String name;
    private final Material material;
    private final PotionEffectType effect;
    private final int amplifier;
    private final int duration;
    private final double priceVault; // 金幣價格
    private final int pricePoints;   // 極光幣價格
    private final List<String> lore;

    public BuffData(String id, String name, Material material, PotionEffectType effect, int amplifier, int duration, double priceVault, int pricePoints, List<String> lore) {
        this.id = id;
        this.name = name;
        this.material = material;
        this.effect = effect;
        this.amplifier = amplifier;
        this.duration = duration;
        this.priceVault = priceVault;
        this.pricePoints = pricePoints;
        this.lore = lore;
    }

    public String getId() { return this.id; }
    public String getName() { return this.name; }
    public Material getMaterial() { return this.material; }
    public PotionEffectType getEffect() { return this.effect; }
    public int getAmplifier() { return this.amplifier; }
    public int getDuration() { return this.duration; }
    public double getPriceVault() { return this.priceVault; }
    public int getPricePoints() { return this.pricePoints; }
    public List<String> getLore() { return this.lore; }
}