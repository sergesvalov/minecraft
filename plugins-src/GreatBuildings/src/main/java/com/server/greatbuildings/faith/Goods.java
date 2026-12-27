package com.server.greatbuildings.faith;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Villager;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.inventory.meta.BookMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/** What the merchants of the outer court sell (prices are in emeralds) and what treasure chests hold. */
final class Goods {

    private static final int MAX_USES = 64;
    /** Stall number of the shop-house; 0..2 are the temple court. */
    static final int SHOP = 100;

    private Goods() {
    }

    static Villager spawnMerchant(FaithManager faith, World world, Location spot, int stall) {
        return world.spawn(spot, Villager.class, v -> {
            v.setAI(false);
            v.setVillagerType(Villager.Type.DESERT);
            switch (stall) {
                case 0 -> {
                    faith.prepare(v, "faith.temple.merchants.candles", NamedTextColor.GOLD);
                    v.setProfession(Villager.Profession.CARTOGRAPHER);
                    v.setRecipes(List.of(
                            sell(1, named(Material.WHITE_CANDLE, 4, "Свеча Первого Света")),
                            sell(2, named(Material.LANTERN, 2, "Фонарь паломника")),
                            sell(3, named(Material.BLAZE_POWDER, 2, "Благовоние из Незера")),
                            sell(5, teaching(faith))));
                }
                case 1 -> {
                    faith.prepare(v, "faith.temple.merchants.bread", NamedTextColor.GOLD);
                    v.setProfession(Villager.Profession.FARMER);
                    v.setRecipes(List.of(
                            sell(1, named(Material.BREAD, 6, "Дорожная лепёшка")),
                            sell(1, named(Material.HONEY_BOTTLE, 2, "Мёд праздничного стола")),
                            sell(2, named(Material.GOLDEN_CARROT, 4, "Золотая морковь Дня Покоя")),
                            sell(1, named(Material.WHEAT, 8, "Сноп первого урожая"))));
                }
                case SHOP -> {
                    faith.prepare(v, "faith.shop.merchant.name", NamedTextColor.GOLD);
                    v.setProfession(Villager.Profession.MASON);
                    v.setRecipes(List.of(
                            buy(new ItemStack(Material.WHEAT, 16), 1),
                            buy(new ItemStack(Material.WHITE_WOOL, 12), 1),
                            sell(1, named(Material.FLOWER_POT, 2, "Меловая чаша")),
                            sell(2, named(Material.DECORATED_POT, 1, "Глиняный кувшин")),
                            sell(1, named(Material.CANDLE, 3, "Масляный светильник")),
                            sell(1, named(Material.BREAD, 4, "Ячменная лепёшка")),
                            sell(1, named(Material.SWEET_BERRIES, 8, "Сушёные финики")),
                            sell(2, named(Material.HONEY_BOTTLE, 2, "Финиковый мёд")),
                            sell(1, named(Material.COOKED_COD, 4, "Солёная рыба с озера")),
                            sell(2, named(Material.WHITE_WOOL, 6, "Тонкий лён")),
                            sell(3, named(Material.BLUE_WOOL, 4, "Шерсть, крашенная индиго")),
                            sell(3, named(Material.HONEYCOMB, 2, "Душистый бальзам")),
                            sell(1, named(Material.PAPER, 6, "Листы папируса"))));
                }
                default -> {
                    faith.prepare(v, "faith.temple.merchants.cloth", NamedTextColor.GOLD);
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

    /** Contents of a treasure chest: always some common things and one relic, rarely a second one. */
    static List<ItemStack> treasure(Cult cult, RandomGenerator random) {
        List<ItemStack> items = new ArrayList<>();
        items.add(new ItemStack(Material.EMERALD, random.nextInt(3, 9)));
        items.add(new ItemStack(Material.GOLD_INGOT, random.nextInt(2, 7)));
        if (random.nextDouble() < 0.5) {
            items.add(new ItemStack(Material.DIAMOND, random.nextInt(1, 4)));
        }
        List<ItemStack> relics = new ArrayList<>(cult == Cult.APOLLO
                ? List.of(named(Material.BOW, 1, "Лук Квадриона"), named(Material.SPECTRAL_ARROW, 16, "Солнечные стрелы"),
                        named(Material.GOLDEN_HELMET, 1, "Венок Квадриона"), named(Material.GOLDEN_APPLE, 2, "Яблоко древних богов"),
                        named(Material.MUSIC_DISC_CAT, 1, "Песнь золотой лиры"))
                : List.of(named(Material.GOLDEN_APPLE, 2, "Плод Первого Сада"), named(Material.CLOCK, 1, "Часы Дня Покоя"),
                        named(Material.SPYGLASS, 1, "Око паломника"), named(Material.ENCHANTED_GOLDEN_APPLE, 1, "Дар Творца Кубов"),
                        named(Material.BELL, 1, "Колокол Перехода")));
        for (int n = random.nextDouble() < 0.2 ? 2 : 1; n > 0; n--) {
            ItemStack relic = relics.remove(random.nextInt(relics.size()));
            if (relic.getType() == Material.BOW) {
                relic.addEnchantment(Enchantment.POWER, 3);
                relic.addEnchantment(Enchantment.UNBREAKING, 2);
            }
            items.add(relic);
        }
        return items;
    }

    private static MerchantRecipe sell(int emeralds, ItemStack goods) {
        MerchantRecipe recipe = new MerchantRecipe(goods, MAX_USES);
        recipe.setExperienceReward(false);
        recipe.addIngredient(new ItemStack(Material.EMERALD, emeralds));
        return recipe;
    }

    private static MerchantRecipe buy(ItemStack goods, int emeralds) {
        MerchantRecipe recipe = new MerchantRecipe(new ItemStack(Material.EMERALD, emeralds), MAX_USES);
        recipe.setExperienceReward(false);
        recipe.addIngredient(goods);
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
            for (String page : faith.plugin().getConfig().getStringList("faith.temple.book")) {
                meta.addPages(Component.text(page));
            }
        });
        return book;
    }
}
