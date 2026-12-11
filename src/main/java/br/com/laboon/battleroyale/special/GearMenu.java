package br.com.laboon.battleroyale.special;

import br.com.laboon.bukkit.api.gui.custom.core.GuiText;
import br.com.laboon.bukkit.api.gui.custom.core.Rect;
import br.com.laboon.bukkit.api.gui.custom.core.Slots;
import br.com.laboon.bukkit.api.gui.custom.core.Sprite;
import br.com.laboon.bukkit.api.gui.custom.menu.ClickContext;
import br.com.laboon.bukkit.api.gui.custom.menu.GuiService;
import br.com.laboon.bukkit.api.gui.custom.menu.Menu;
import br.com.laboon.bukkit.api.gui.custom.menu.MenuSession;
import br.com.laboon.bukkit.api.gui.custom.menu.RenderContext;
import br.com.laboon.bukkit.api.gui.custom.menu.Widget;
import br.com.laboon.bukkit.api.gui.custom.widget.Decor;
import br.com.laboon.bukkit.api.gui.custom.widget.Paginator;
import br.com.laboon.bukkit.api.gui.custom.widget.Text;
import br.com.laboon.bukkit.api.resourcepack.TextureResourceManager;
import br.com.laboon.bukkit.cosmetic.Cosmetic;
import br.com.laboon.bukkit.cosmetic.CosmeticAccess;
import br.com.laboon.bukkit.cosmetic.CosmeticCatalog;
import br.com.laboon.bukkit.cosmetic.CosmeticCategory;
import br.com.laboon.bukkit.cosmetic.CosmeticService;
import br.com.laboon.bukkit.cosmetic.CosmeticSprites;
import br.com.laboon.bukkit.gui.LaboonMenus;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Menu de jaulas e gliders da ilha de espera, no mesmo layout dos cosméticos do lobby: janela cinza com a aba do
 * título, fechar e informações no topo, uma aba por categoria (Jaula, Glider), a lista paginada 9x3 na grade de slots
 * e a paginação embaixo. As texturas são as do lobby, copiadas para {@code resourcepack/gui/br} do Battle Royale (as
 * mesmas posições do {@code MenuKit} do lobby). Escolhas e compras são as do {@link CosmeticService} do Laboon.
 *
 * <p>Os glifos de cada altura são reservados em {@link #create}, no onEnable, antes de o Laboon exportar o pack.
 */
public final class GearMenu {

    static final String ID = "battleroyale:cosmetics";
    private static final String TABS = "br-gear";
    private static final String LIST = "br-gear";
    private static final List<CosmeticCategory> CATEGORIES = List.of(CosmeticCategory.CAGE, CosmeticCategory.GLIDER);

    // geometria do lobby (LobbyGuiSkin / MenuKit)
    private static final int ROWS = 6;
    private static final int TAB_Y = -2;
    private static final int TITLE_Y = 4;
    private static final int[] TAB_WIDTHS = {48, 64, 80, 96, 112, 128, 144, 160};
    private static final int CATEGORY_TAB_W = 79;
    private static final int PAGER_W = 28;
    private static final int PAGE_BAR_W = 96;
    private static final Rect LIST_AREA = new Rect(0, 2, 9, 3);
    private static final int PAGER_ROW = 5;
    private static final TextColor DARK = TextColor.color(0x404040);
    private static final TextColor LIGHT = TextColor.color(0xFFFFFF);
    /** Duração da prévia (o modelo some sozinho em ~100 ticks); depois a tela volta. */
    private static final long PREVIEW_TICKS = 100L;
    private static final String TITLE = "Cosméticos";

    private static final MiniMessage MINI = MiniMessage.miniMessage();

    /** Um cosmético visto por um jogador (o paginador só entrega o valor ao montar o ícone). */
    private record Entry(Cosmetic cosmetic, Player viewer) {
    }

    private final Plugin plugin;
    private final GuiService gui;
    private final TextureResourceManager textures;
    private final Supplier<CosmeticService> service;
    private final Supplier<LaboonMenus> menus;
    private final Predicate<Player> canReopen;
    private final String namespace;
    private final NamespacedKey blankModel;
    private final Set<UUID> previewing = new HashSet<>();
    private Menu menu;

    private GearMenu(Plugin plugin, GuiService gui, TextureResourceManager textures, Supplier<CosmeticService> service,
                     Supplier<LaboonMenus> menus, Predicate<Player> canReopen) {
        this.plugin = plugin;
        this.gui = gui;
        this.textures = textures;
        this.service = service;
        this.menus = menus;
        this.canReopen = canReopen;
        this.namespace = plugin.getName().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.-]", "_");
        this.blankModel = new NamespacedKey(gui.glyphs().namespace(), "blank");
    }

    /**
     * Monta o menu e reserva os glifos.
     *
     * @param canReopen se a tela pode voltar no fim de uma prévia (o jogador ainda está na ilha de espera)
     * @return {@code null} sem o Laboon completo ou sem alguma textura (o item avisa que o menu está indisponível)
     */
    public static GearMenu create(Plugin plugin, GuiService gui, TextureResourceManager textures,
                                  Supplier<CosmeticService> service, Supplier<LaboonMenus> menus,
                                  Predicate<Player> canReopen) {
        if (gui == null || textures == null || service == null) return null;
        try {
            GearMenu out = new GearMenu(plugin, gui, textures, service, menus, canReopen);
            out.menu = out.build();
            gui.register(out.menu);
            gui.warmUp(out.menu);
            return out;
        } catch (RuntimeException | LinkageError e) {
            plugin.getLogger().warning("[Cosméticos] menu de jaulas e gliders indisponível: " + e);
            return null;
        }
    }

    /** Abre o menu (a aba e a página voltam para o começo). */
    public boolean open(Player player) {
        if (service.get() == null) return false;
        gui.open(player, menu);
        return true;
    }

    // ------------------------------------------------------------------ tela

    private Menu build() {
        List<Widget> decor = new ArrayList<>();
        List<Widget> widgets = new ArrayList<>();
        List<Widget> texts = new ArrayList<>();

        // cantos: fechar e informações
        decor.add(Decor.of(sprite("small_close"), cellX(0) + 1, cellY(0) + 2));
        widgets.add(new Cells(Rect.cell(0, 0), s -> item(Material.BARRIER, "<red>Fechar"), s -> true, ClickContext::close));
        decor.add(Decor.of(sprite("small_info"), cellX(8) + 1, cellY(0) + 2));
        widgets.add(new Cells(Rect.cell(8, 0), s -> item(Material.BOOK, "<white>" + TITLE,
                "<gray>Jaula em que você começa a", "<gray>partida e glider com que volta",
                "<gray>ao mapa no primeiro PvP.", "", "<gray>Clique para usar ou comprar;",
                "<gray>clique direito para visualizar."), s -> true, null));

        // abas de categoria (linha 1), dividindo a largura como no lobby
        int n = CATEGORIES.size();
        int[] owner = new int[9];
        for (int c = 0; c < 9; c++) {
            int center = 7 + 18 * c + 9;
            owner[c] = Math.max(0, Math.min(n - 1, (center - 8) / (CATEGORY_TAB_W + 2)));
        }
        for (int i = 0; i < n; i++) {
            CosmeticCategory category = CATEGORIES.get(i);
            int index = i;
            int first = -1, last = -1;
            for (int c = 0; c < 9; c++) if (owner[c] == index) { if (first < 0) first = c; last = c; }
            Sprite off = sprite("ctab_" + CATEGORY_TAB_W + "_" + glyph(category));
            Sprite on = sprite("ctab_" + CATEGORY_TAB_W + "_" + glyph(category) + "_on");
            Predicate<MenuSession> selected = s -> openTab(s) == category;
            decor.add(Decor.dynamic(s -> safeTest(selected, s) ? on : off, 8 + i * (CATEGORY_TAB_W + 2), cellY(1) + 2, off, on));
            widgets.add(new Cells(new Rect(first, 1, last - first + 1, 1), s -> tabIcon(s.player(), category), s -> true, ctx -> {
                ctx.state("tab:" + TABS, (String) null).set(category.id());
                ctx.state("paginator:" + LIST, 0).set(0);
                ctx.refresh();
            }));
        }

        // lista 9x3 na grade de slots
        decor.add(Decor.of(sprite("slots_9x3"), cellX(0), cellY(LIST_AREA.row())));
        Paginator<Entry> list = new Paginator<>(LIST, LIST_AREA, s -> {
            if (s == null || s.player() == null) return List.of();
            List<Entry> out = new ArrayList<>();
            CosmeticCatalog.of(openTab(s)).forEach(cosmetic -> out.add(new Entry(cosmetic, s.player())));
            return out;
        }, this::icon, (ctx, entry) -> {
            if (ctx.isRight()) {
                preview(ctx.player(), entry.cosmetic());
                return;
            }
            choose(ctx.player(), entry.cosmetic(), ctx::refresh);
        });
        widgets.add(list);

        // paginação: ‹ (colunas 0-1), página no meio, › (colunas 7-8)
        Predicate<MenuSession> hasPrev = s -> list.page(s) > 0;
        Predicate<MenuSession> hasNext = s -> list.page(s) + 1 < list.pages(s);
        int y = cellY(PAGER_ROW) + 5;
        int left = cellX(0) + 1;
        int right = 176 - left - PAGER_W;
        Sprite prevOn = sprite("pager_left"), prevOff = sprite("pager_left_off");
        Sprite nextOn = sprite("pager_right"), nextOff = sprite("pager_right_off");
        decor.add(Decor.dynamic(s -> safeTest(hasPrev, s) ? prevOn : prevOff, left, y, prevOn, prevOff));
        decor.add(Decor.dynamic(s -> safeTest(hasNext, s) ? nextOn : nextOff, right, y, nextOn, nextOff));
        int barX = left + PAGER_W + 4;
        decor.add(Decor.of(sprite("page_bar"), barX, y));
        texts.add(text(barX + PAGE_BAR_W / 2, y + 2, s -> (list.page(s) + 1) + "/" + Math.max(1, list.pages(s)), LIGHT));
        widgets.add(new Cells(new Rect(0, PAGER_ROW, 2, 1), s -> item(Material.ARROW, "<gray>Página anterior"), hasPrev,
                ctx -> list.prev(ctx.session())));
        widgets.add(new Cells(new Rect(7, PAGER_ROW, 2, 1), s -> item(Material.ARROW, "<gray>Próxima página"), hasNext,
                ctx -> list.next(ctx.session())));

        Menu.Builder builder = Menu.builder(ID).rows(ROWS);
        builder.add(Decor.of(sprite("window_" + ROWS), 0, 0));
        Sprite tab = titleTab(GuiText.width(GuiText.Style.MINI, TITLE));
        builder.add(Decor.of(tab, 88 - tab.pixelWidth() / 2, TAB_Y));
        decor.forEach(builder::add);
        widgets.forEach(builder::add);
        texts.forEach(builder::add);
        gui.glyphs().textFont(GuiText.Style.MINI, TITLE_Y);
        builder.add(Text.mini(88, TITLE_Y, Text.Align.CENTER, GuiText.fit(GuiText.Style.MINI, TITLE, 150), DARK));
        return builder.build();
    }

    /** Aba aberta guardada na sessão, ou a primeira (Jaula). */
    private static CosmeticCategory openTab(MenuSession s) {
        String open = s == null ? null : s.<String>state("tab:" + TABS, null).get();
        for (CosmeticCategory category : CATEGORIES) if (category.id().equals(open)) return category;
        return CATEGORIES.getFirst();
    }

    private static String glyph(CosmeticCategory category) {
        return category == CosmeticCategory.GLIDER ? "wings" : "island";
    }

    private ItemStack tabIcon(Player player, CosmeticCategory category) {
        CosmeticService cosmetics = service.get();
        List<Cosmetic> all = CosmeticCatalog.of(category);
        long unlocked = player == null || cosmetics == null ? 0
                : all.stream().filter(x -> cosmetics.access(player, x).unlocked()).count();
        Cosmetic active = player == null || cosmetics == null ? null : cosmetics.active(player, category);
        return item(category == CosmeticCategory.GLIDER ? Material.ELYTRA : Material.IRON_BARS,
                "<yellow>" + (category == CosmeticCategory.GLIDER ? "Glider" : "Jaula"),
                "<gray>" + unlocked + "/" + all.size() + " desbloqueados",
                active == null ? "<gray>Nenhum em uso" : "<gray>Em uso: <white>" + name(player, active));
    }

    private ItemStack icon(Entry entry) {
        Cosmetic cosmetic = entry.cosmetic();
        Player player = entry.viewer();
        CosmeticService cosmetics = service.get();
        CosmeticAccess access = cosmetics == null ? CosmeticAccess.RANK_ONLY : cosmetics.access(player, cosmetic);
        boolean active = player != null && cosmetics != null && cosmetic.equals(cosmetics.active(player, cosmetic.category()));
        List<String> lore = new ArrayList<>();
        lore.add("<gray>Raridade: " + rarity(cosmetic));
        lore.add("");
        switch (access) {
            case FREE, RANK, OWNED -> lore.add(active ? "<green>Em uso" : "<yellow>Clique para usar");
            case PURCHASABLE -> lore.add("<yellow>Clique para comprar por <gold>" + String.format(Locale.ROOT, "%,d",
                    cosmetic.price()).replace(',', '.') + " coins");
            case RANK_ONLY -> lore.add("<red>Exclusivo do rank " + (cosmetic.rank() == null ? "?" : cosmetic.rank().getDisplayName()));
        }
        lore.add("<aqua>Clique direito: visualizar");
        if (!access.unlocked()) {
            ItemStack lock = decorate(new ItemStack(Material.IRON_BARS), "<gray>" + name(player, cosmetic), lore, false);
            lock.editMeta(meta -> meta.setItemModel(new NamespacedKey(namespace, "custom/item/br/lock")));
            return lock;
        }
        return decorate(CosmeticSprites.item(cosmetic.icon()), "<white>" + name(player, cosmetic), lore, active);
    }

    // ------------------------------------------------------------------ ações

    private void choose(Player player, Cosmetic cosmetic, Runnable refresh) {
        CosmeticService cosmetics = service.get();
        if (cosmetics == null) return;
        CosmeticAccess access = cosmetics.access(player, cosmetic);
        if (access.unlocked()) {
            if (cosmetics.select(player, cosmetic.category(), cosmetic)) refresh.run();
            return;
        }
        if (access == CosmeticAccess.RANK_ONLY) {
            player.sendMessage(mini("<red>Este cosmético é exclusivo de rank."));
            return;
        }
        // compra: I/O fora da main thread, resposta de volta nela
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            CosmeticService.PurchaseResult result = cosmetics.purchase(player, cosmetic);
            Bukkit.getScheduler().runTask(plugin, () -> {
                switch (result) {
                    case BOUGHT -> player.sendMessage(mini("<green>Comprado: <white>" + name(player, cosmetic)));
                    case NOT_ENOUGH_COINS -> player.sendMessage(mini("<red>Coins insuficientes."));
                    case ALREADY_UNLOCKED -> cosmetics.select(player, cosmetic.category(), cosmetic);
                    default -> player.sendMessage(mini("<red>Não foi possível comprar agora."));
                }
                refresh.run();
            });
        });
    }

    /** Fecha a tela, mostra o modelo 4 blocos à frente e reabre a tela no fim (se ainda estiver na ilha). */
    private void preview(Player player, Cosmetic cosmetic) {
        CosmeticService cosmetics = service.get();
        if (cosmetics == null || !previewing.add(player.getUniqueId())) return;
        player.closeInventory();
        player.sendActionBar(mini("<yellow>Visualizando " + name(player, cosmetic) + "..."));
        cosmetics.preview(player, cosmetic);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            previewing.remove(player.getUniqueId());
            if (player.isOnline() && canReopen.test(player)) open(player);
        }, PREVIEW_TICKS);
    }

    // ------------------------------------------------------------------ textos e itens

    private String name(Player player, Cosmetic cosmetic) {
        try {
            LaboonMenus laboon = menus.get();
            if (laboon != null && laboon.kit() != null) {
                String key = cosmetic.languageKey() + ".name";
                String value = laboon.kit().plain(player, key);
                if (value != null && !value.isBlank() && !value.equals(key)) return value;
            }
        } catch (RuntimeException | LinkageError ignored) {
            // sem tradução: o id
        }
        return pretty(cosmetic.id());
    }

    private static String rarity(Cosmetic cosmetic) {
        String hex = String.format("#%06X", cosmetic.rarity().color().value());
        return "<" + hex + ">" + switch (cosmetic.rarity()) {
            case COMMON -> "Comum";
            case RARE -> "Raro";
            case EPIC -> "Épico";
            case LEGENDARY -> "Lendário";
        };
    }

    private static String pretty(String id) {
        StringBuilder out = new StringBuilder();
        for (String part : id.toLowerCase(Locale.ROOT).split("[_-]")) {
            if (part.isEmpty()) continue;
            if (!out.isEmpty()) out.append(' ');
            out.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return out.toString();
    }

    private static Component mini(String text) {
        return MINI.deserialize(text).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    private static ItemStack item(Material material, String name, String... lore) {
        return decorate(new ItemStack(material), name, List.of(lore), false);
    }

    private static ItemStack decorate(ItemStack base, String name, List<String> lore, boolean glow) {
        ItemStack item = base.clone();
        item.setAmount(1);
        item.editMeta(meta -> {
            meta.displayName(mini(name));
            List<Component> lines = new ArrayList<>(lore.size());
            for (String line : lore) lines.add(line.isEmpty() ? Component.empty() : mini(line));
            meta.lore(lines);
            meta.addItemFlags(ItemFlag.values());
            if (glow) meta.setEnchantmentGlintOverride(true);
        });
        return item;
    }

    private Sprite sprite(String name) {
        return textures.guiSprite(namespace, "gui/br/" + name);
    }

    /** A aba de título mais estreita em que o texto cabe (6 px de folga de cada lado). */
    private Sprite titleTab(int textWidth) {
        for (int w : TAB_WIDTHS) if (textWidth + 12 <= w) return sprite("tab_" + w);
        return sprite("tab_" + TAB_WIDTHS[TAB_WIDTHS.length - 1]);
    }

    private Text text(int x, int y, Function<MenuSession, String> value, TextColor color) {
        gui.glyphs().textFont(GuiText.Style.MINI, y);
        return Text.dynamic(GuiText.Style.MINI, x, y, Text.Align.CENTER, s -> {
            try {
                String v = value.apply(s);
                return GuiText.fit(GuiText.Style.MINI, v == null ? "" : v, 90);
            } catch (RuntimeException e) {
                return "";
            }
        }, s -> color);
    }

    /** Canto superior esquerdo da moldura do slot. */
    private static int cellX(int col) { return Slots.x(Slots.slot(col, 0)) - 1; }

    private static int cellY(int row) { return Slots.y(Slots.slot(0, row)) - 1; }

    private static boolean safeTest(Predicate<MenuSession> p, MenuSession s) {
        try {
            return p.test(s);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * Região clicável desenhada pela textura: em todas as células vai o item com o modelo vazio do Laboon (tooltip
     * sem ícone).
     */
    private final class Cells implements Widget {
        private final Rect rect;
        private final Function<MenuSession, ItemStack> icon;
        private final Predicate<MenuSession> visible;
        private final Consumer<ClickContext> click;

        Cells(Rect rect, Function<MenuSession, ItemStack> icon, Predicate<MenuSession> visible, Consumer<ClickContext> click) {
            this.rect = rect;
            this.icon = icon;
            this.visible = visible;
            this.click = click;
        }

        @Override
        public boolean visible(MenuSession session) {
            return safeTest(visible, session);
        }

        @Override
        public void render(RenderContext ctx) {
            if (ctx.titleOnly()) {
                for (int slot : rect.slots()) ctx.claim(slot);
                return;
            }
            ItemStack stack;
            try {
                stack = icon.apply(ctx.session());
            } catch (RuntimeException e) {
                stack = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
            }
            ItemStack blank = stack.clone();
            blank.setAmount(1);
            blank.editMeta(meta -> meta.setItemModel(blankModel));
            for (int slot : rect.slots()) ctx.item(slot, blank);
        }

        @Override
        public void onClick(ClickContext ctx) {
            if (click == null) return;
            if (!ctx.session().cooldownReady(this, 150)) return;
            ctx.sound(Sound.UI_BUTTON_CLICK, 0.6f, 1f);
            click.accept(ctx);
        }
    }
}
