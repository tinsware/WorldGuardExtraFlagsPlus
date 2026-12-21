package dev.tins.worldguardextraflagsplus.flags.helpers;

import org.bukkit.Material;
import org.bukkit.Tag;

public enum InteractGroup {
    DOORS,
    TRAPDOORS,
    FENCE_GATES,
    SHELVES,
    BOOKSHELVES,
    FLOWER_POTS,
    /** Entities, not blocks: never matches a material, BlockInteractListener checks it by entity type. */
    CUSHIONS;


    public boolean matches(Material material) {
        return switch (this) {
            case DOORS -> material.toString().endsWith("_DOOR");
            case TRAPDOORS -> material.toString().endsWith("_TRAPDOOR");
            case FENCE_GATES -> material.toString().endsWith("_FENCE_GATE");
            case SHELVES -> material.toString().endsWith("_SHELF");
            case BOOKSHELVES -> material.toString().endsWith("_BOOKSHELF");
            case FLOWER_POTS -> Tag.FLOWER_POTS.isTagged(material);
            default -> false;
        };
    }
}
