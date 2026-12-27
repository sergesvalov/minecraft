package com.server.greatbuildings.faith;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Villager;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.inventory.meta.BookMeta;

import java.util.List;

/** What the merchants of the outer court sell. Prices are in emeralds. */
final class Goods {

    private static final int MAX_USES = 64;

    private Goods() {
    }

    static Villager spawnMerchant(FaithManager faith, World world, Location spot, int stall) {
        return world.spawn(spot, Villager.class, v -> {
            v.setAI(false);
            v.setVillagerType(Villager.Type.DESERT);
            switch (stall) {
                case 0 -> {
                    faith.prepare(v, "faith.merchants.candles", "Торговец светом", NamedTextColor.GOLD);
                    v.setProfession(Villager.Profession.CARTOGRAPHER);
                    v.setRecipes(List.of(
                            sell(1, named(Material.WHITE_CANDLE, 4, "Свеча Первого Света")),
                            sell(2, named(Material.LANTERN, 2, "Фонарь паломника")),
                            sell(3, named(Material.BLAZE_POWDER, 2, "Благовоние из Незера")),
                            sell(5, teaching(faith))));
                }
                case 1 -> {
                    faith.prepare(v, "faith.merchants.bread", "Торговец хлебом", NamedTextColor.GOLD);
                    v.setProfession(Villager.Profession.FARMER);
                    v.setRecipes(List.of(
                            sell(1, named(Material.BREAD, 6, "Дорожная лепёшка")),
                            sell(1, named(Material.HONEY_BOTTLE, 2, "Мёд праздничного стола")),
                            sell(2, named(Material.GOLDEN_CARROT, 4, "Золотая морковь Дня Покоя")),
                            sell(1, named(Material.WHEAT, 8, "Сноп первого урожая"))));
                }
                default -> {
                    faith.prepare(v, "faith.merchants.cloth", "Торговец тканями", NamedTextColor.GOLD);
                    v.setProfession(Villager.Profession.SHEPHERD);
                    v.setRecipes(List.of(
                            sell(1, named(Material.BLUE_WOOL, 4, "Синяя ткань неба")),
                            sell(1, named(Material.PURPLE_WOOL, 4, "Пурпурная ткань Края")),
                            sell(1, named(Material.RED_WOOL, 4, "Красная ткань Незера")),
                            sell(2, named(Material.WHITE_BANNER, 1, "Стяг паломника"))));
                }
            }
        });
    }

    private static MerchantRecipe sell(int emeralds, ItemStack goods) {
        MerchantRecipe recipe = new MerchantRecipe(goods, MAX_USES);
        recipe.setExperienceReward(false);
        recipe.addIngredient(new ItemStack(Material.EMERALD, emeralds));
        return recipe;
    }

    private static ItemStack named(Material material, int amount, String name) {
        ItemStack item = new ItemStack(material, amount);
        item.editMeta(meta -> meta.displayName(
                Component.text(name, NamedTextColor.GOLD).decoration(TextDecoration.ITALIC, false)));
        return item;
    }

    private static ItemStack teaching(FaithManager faith) {
        ItemStack book = new ItemStack(Material.WRITTEN_BOOK);
        book.editMeta(BookMeta.class, meta -> {
            meta.title(Component.text("Учение о Первом Блоке"));
            meta.author(Component.text("Хранители Света"));
            for (String page : faith.plugin().getConfig().getStringList("faith.book")) {
                meta.addPages(Component.text(page));
            }
        });
        return book;
    }
}
