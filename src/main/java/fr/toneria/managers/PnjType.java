package fr.toneria.managers;

import org.bukkit.entity.Villager;

public enum PnjType {
    BLOC("Bloc", "Bloc.yml", Villager.Profession.MASON),
    ITEM("Item", "Item.yml", Villager.Profession.CLERIC),
    BANQUIER("Banquier", "Banque.yml", Villager.Profession.CARTOGRAPHER);

    private final String displayName;
    private final String fileName;
    private final Villager.Profession profession;

    PnjType(String displayName, String fileName, Villager.Profession profession) {
        this.displayName = displayName;
        this.fileName = fileName;
        this.profession = profession;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getFileName() {
        return fileName;
    }

    public Villager.Profession getProfession() {
        return profession;
    }
}
