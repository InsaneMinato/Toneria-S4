package fr.toneria.managers;

import fr.toneria.Main;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Villager;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class PnjManager {

    private static final int DEFAULT_MAX_USES = 999999;

    private final Main plugin;
    private final NamespacedKey moneyKey;
    private final NamespacedKey banquierKey;

    public PnjManager(Main plugin) {
        this.plugin = plugin;
        moneyKey = new NamespacedKey(plugin, "money");
        banquierKey = new NamespacedKey(plugin, "banquier");

    }

    public void ensureTradeFiles() {
        ensureTradeFile(PnjType.BLOC);
        ensureTradeFile(PnjType.ITEM);
    }

    public Villager spawnNpc(Location location, PnjType type) {
        if (location == null || location.getWorld() == null) {
            throw new IllegalArgumentException("Location invalide pour le spawn du PNJ.");
        }

        Location spawnLocation = location.clone().add(0.5D, 0D, 0.5D);

        Villager villager = location.getWorld().spawn(spawnLocation, Villager.class, spawned -> {
            spawned.setCustomName(ChatColor.GOLD + "PNJ " + type.getDisplayName());
            spawned.setCustomNameVisible(true);
            spawned.setInvulnerable(true);
            spawned.setSilent(true);
            spawned.setAI(false);
            spawned.setCollidable(false);
            spawned.setGravity(false);
            spawned.setRemoveWhenFarAway(false);
            spawned.setPersistent(true);
            spawned.setProfession(type.getProfession());
        });

        loadTrades(type, villager);
        return villager;
    }

    public void loadTrades(PnjType type, Villager villager) {
        if(type.getDisplayName().equals("Banquier")){
            setupBanquier(villager);
        }

        File file = getTradeFile(type);
        if (!file.exists()) {
            plugin.getLogger().warning("[Toneria] Fichier de trades introuvable pour " + type.name() + " : " + file.getName());
            return;
        }

        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(file);
        List<MerchantRecipe> recipes = new ArrayList<>();

        for (String inputAmountKey : cfg.getKeys(false)) {
            int inputAmount = parsePositiveInt(inputAmountKey, "quantité d'entrée", file);
            if (inputAmount <= 0) {
                continue;
            }

            ConfigurationSection priceSection = cfg.getConfigurationSection(inputAmountKey);
            if (priceSection == null) {
                continue;
            }

            for (String moneyKey : priceSection.getKeys(false)) {
                int moneyAmount = parsePositiveInt(moneyKey, "quantité d'argent", file);
                if (moneyAmount <= 0) {
                    continue;
                }

                List<String> materialNames = priceSection.getStringList(moneyKey);
                if (materialNames.isEmpty()) {
                    continue;
                }

                for (String rawMaterialName : materialNames) {
                    Material material = parseMaterial(rawMaterialName);
                    if (material == null) {
                        plugin.getLogger().warning("[Toneria] Material invalide ignoré dans " + file.getName() + " : " + rawMaterialName);
                        continue;
                    }

                    if (inputAmount > material.getMaxStackSize()) {
                        plugin.getLogger().warning("[Toneria] Quantité " + inputAmount + " trop grande pour " + material.name()
                                + " dans " + file.getName() + " ; trade ignoré.");
                        continue;
                    }

                    ItemStack input = new ItemStack(material, inputAmount);
                    ItemStack money = createMoneyItem(Material.PAPER, moneyAmount);

                    MerchantRecipe recipe = new MerchantRecipe(money, DEFAULT_MAX_USES);
                    recipe.addIngredient(new ItemStack(input.getType(), inputAmount));
                    recipes.add(recipe);
                }
            }
        }

        villager.setRecipes(recipes);
        plugin.getLogger().info("[Toneria] " + recipes.size() + " trade(s) chargé(s) pour le PNJ " + type.name() + ".");
    }

    public void setupBanquier(Villager villager){
        villager.getPersistentDataContainer().set(
                banquierKey,
                PersistentDataType.BYTE,
                (byte) 1
        );
    }

    public NamespacedKey getBanquierKey() {
        return banquierKey;
    }


    public void ensureTradeFile(PnjType type) {
        File file = getTradeFile(type);
        if (file.exists()) {
            return;
        }

        File parent = file.getParentFile();
        if (parent != null) {
            parent.mkdirs();
        }

        try {
            if (file.createNewFile()) {
                plugin.getLogger().info("[Toneria] Fichier créé : " + file.getName());
            }
        } catch (IOException e) {
            plugin.getLogger().severe("[Toneria] Impossible de créer " + file.getName() + " : " + e.getMessage());
        }
    }

    public File getTradeFile(PnjType type) {
        return new File(plugin.getDataFolder(), type.getFileName());
    }

    public int parsePositiveInt(String raw, String label, File file) {
        try {
            int value = Integer.parseInt(raw.trim());
            if (value <= 0) {
                plugin.getLogger().warning("[Toneria] " + label + " invalide dans " + file.getName() + " : " + raw);
                return -1;
            }
            return value;
        } catch (NumberFormatException e) {
            plugin.getLogger().warning("[Toneria] Clé numérique invalide dans " + file.getName() + " : " + raw);
            return -1;
        }
    }

    public Material parseMaterial(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }

        String normalized = raw.trim().toUpperCase(Locale.ROOT)
                .replace("MATERIAL.", "")
                .replace(' ', '_')
                .replace('-', '_');

        return Material.matchMaterial(normalized);
    }

    public ItemStack createMoneyItem(Material material, int amount) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        int billetModeleData = 111;
        int liasseModeleData = 111;
        int sacModeleData = 111;

        if(amount < 10){
            meta.setDisplayName("Billet");
            meta.getPersistentDataContainer().set(
                    moneyKey,
                    PersistentDataType.STRING,
                    "billet"
            );
            item.setAmount(amount);
            meta.setCustomModelData(billetModeleData);
        } else if(amount < 100){
            meta.setDisplayName("Liasse");
            meta.getPersistentDataContainer().set(
                    moneyKey,
                    PersistentDataType.STRING,
                    "liasse"
            );
            item.setAmount(amount/10);
            meta.setCustomModelData(liasseModeleData);
        } else {
            meta.setDisplayName("Sac");
            meta.getPersistentDataContainer().set(
                    moneyKey,
                    PersistentDataType.STRING,
                    "sac"
            );
            item.setAmount(amount/100);
            meta.setCustomModelData(sacModeleData);
        }

        item.setItemMeta(meta);
        return item;
    }
}
