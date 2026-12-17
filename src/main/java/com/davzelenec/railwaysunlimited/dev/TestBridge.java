package com.davzelenec.railwaysunlimited.dev;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.client.sound.SoundLengths;
import com.davzelenec.railwaysunlimited.client.sound.SpeakerSequencer;
import com.davzelenec.railwaysunlimited.network.SpeakerSequencePayload;
import com.davzelenec.railwaysunlimited.client.ScriptedKeys;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

/**
 * Development only (left out of the jar, like the game tests): lets a script drive the client as a player would.
 * Active only with the system property {@code railways_unlimited.testBridge} (set by the {@code testClient} run).
 * <p>
 * Lines written to {@code run/claude/commands.txt} are run one per tick, top to bottom; the file is taken (deleted)
 * as soon as it is read, so write {@code commands.tmp} and rename it (an empty file is left alone, it may be half
 * written). What happened goes to {@code run/claude/result.txt}, ending with a line {@code DONE}.
 * Mouse and keys go through Minecraft's own input handlers, so they act exactly like real input, but the window does
 * not need focus and the real mouse is left alone. Commands:
 * <pre>
 * newworld NAME              create a new world from the main menu, like its Create New World button: superflat,
 *                            no structures, creative, cheats on, peaceful, always noon (day cycle off);
 *                            then waits until it is loaded
 *                            (a world already open is saved and left first)
 * waitworld                  wait until the world is loaded and no screen is open
 * wait N                     wait N ticks (20 = one second)
 * cmd tp @s 0 80 0           a chat command (without the slash)
 * chat hello                 a chat message
 * look YAW PITCH             set where the player looks;  turn DYAW DPITCH  turns by that much
 * move X Y                   put the cursor at window pixel X Y (same pixels as the screenshots)
 * click left|right|middle [X Y]   press and, a tick later, release a mouse button (at X Y if given)
 * mousedown / mouseup BUTTON hold or let go a mouse button
 * scroll N                   turn the mouse wheel by N notches
 * key NAME                   press and, a tick later, release a key (b, escape, e, f3, left.control, enter, 1 ...)
 * keydown / keyup NAME       hold or let go a key
 * type TEXT                  type text into the focused field
 * screenshot NAME            save run/screenshots/NAME.png
 * clearchat                  empty the chat (F3+D cannot be scripted: F3 is read from the keyboard itself)
 * hud on|off                 show or hide the HUD, like F1
 * state                      write the player's position, look, screen, held item and what is aimed at
 * blocks X1 Y1 Z1 X2 Y2 Z2   write every block in the box with its state (air, grass and dirt left out)
 * entities X1 Y1 Z1 X2 Y2 Z2 write every entity in the box: type, position and bounding box (e.g. super glue)
 * </pre>
 * Announcements heard while a file runs are written as "announce: ...", each file as it starts as "sound start: +ms path (length)". Lines starting with # are comments. A window minimised to the taskbar is restored before a new file is run.
 */
@EventBusSubscriber(modid = RailwaysUnlimited.MOD_ID, value = Dist.CLIENT)
public final class TestBridge {
    private static final boolean ACTIVE = System.getProperty("railways_unlimited.testBridge") != null;
    private static final Deque<String> QUEUE = new ArrayDeque<>();
    private static Path dir;
    private static int waitTicks;
    private static boolean waitWorld;
    /** The world being waited for was just created, so it still needs its test settings. */
    private static boolean freshWorld;
    /** When the last announcement arrived (wall clock), for the start times of its files. */
    private static long announcedAt;
    private static boolean running;
    private static Runnable nextTick;
    private static Method onPress, onMove, onScroll, charTyped;
    private static boolean retrying;

    private TestBridge() {
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        if (!ACTIVE)
            return;
        Minecraft mc = Minecraft.getInstance();
        if (dir == null)
            start(mc);
        if (nextTick != null) {
            Runnable r = nextTick;
            nextTick = null;
            r.run();
        }
        if (QUEUE.isEmpty() && !running)
            readCommands();
        if (waitWorld) {
            if (mc.level == null || mc.player == null || mc.screen != null || mc.getOverlay() != null)
                return;
            waitWorld = false;
            if (freshWorld) {
                // tests want daylight; the mod uses real time anyway, so the day cycle only gets in the way
                freshWorld = false;
                mc.player.connection.sendCommand("gamerule doDaylightCycle false");
                mc.player.connection.sendCommand("time set noon");
            }
            log("world ready");
        }
        if (waitTicks > 0) {
            waitTicks--;
            return;
        }
        if (QUEUE.isEmpty()) {
            if (running && nextTick == null) {
                running = false;
                log("DONE");
            }
            return;
        }
        String line = QUEUE.poll();
        if (!retrying)
            log("> " + line);
        retrying = false;
        try {
            run(mc, line);
        } catch (Exception e) {
            log("ERROR " + e);
        }
    }

    @SubscribeEvent
    public static void onChat(ClientChatReceivedEvent event) {
        // action bar texts repeat every tick, only real chat lines are written down
        if (ACTIVE && running && !(event instanceof ClientChatReceivedEvent.System system && system.isOverlay()))
            log("chat: " + event.getMessage().getString());
    }

    private static void start(Minecraft mc) {
        dir = mc.gameDirectory.toPath().resolve("claude");
        // announcements heard by this player, so a test can check what a speaker said without listening
        SpeakerSequencer.listener = p -> {
            announcedAt = System.currentTimeMillis();
            if (running)
                log("announce: " + clip(p.announcement()));
        };
        // when each file really started (ms after the announcement arrived) and how long it is, for overlaps
        SpeakerSequencer.startListener = path -> {
            if (running)
                log("sound start: +" + (System.currentTimeMillis() - announcedAt) + " ms " + path + " (length "
                    + SoundLengths.millis(path) + " ms)");
        };
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            RailwaysUnlimited.LOGGER.error("Test bridge: cannot create {}", dir, e);
        }
        // keep the game running when another window has focus (not saved to options.txt unless options are saved)
        mc.options.pauseOnLostFocus = false;
        try {
            onPress = MouseHandler.class.getDeclaredMethod("onPress", long.class, int.class, int.class, int.class);
            onMove = MouseHandler.class.getDeclaredMethod("onMove", long.class, double.class, double.class);
            onScroll = MouseHandler.class.getDeclaredMethod("onScroll", long.class, double.class, double.class);
            charTyped = mc.keyboardHandler.getClass().getDeclaredMethod("charTyped", long.class, int.class, int.class);
            for (Method m : new Method[]{onPress, onMove, onScroll, charTyped})
                m.setAccessible(true);
        } catch (ReflectiveOperationException e) {
            RailwaysUnlimited.LOGGER.error("Test bridge: input handlers not found", e);
        }
        RailwaysUnlimited.LOGGER.info("Test bridge listening on {}", dir.resolve("commands.txt"));
    }

    private static void readCommands() {
        Path file = dir.resolve("commands.txt");
        if (!Files.exists(file))
            return;
        try {
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            if (lines.isEmpty())
                return;
            Files.delete(file);
            Files.writeString(dir.resolve("result.txt"), "", StandardCharsets.UTF_8);
            for (String l : lines) {
                String t = l.strip();
                if (!t.isEmpty() && !t.startsWith("#"))
                    QUEUE.add(t);
            }
            running = true;
            restoreWindow();
        } catch (IOException e) {
            RailwaysUnlimited.LOGGER.warn("Test bridge: cannot read {}", file, e);
        }
    }

    /** A window minimised to the taskbar (e.g. after alt-tab) is brought back, so the script sees and draws it. */
    private static void restoreWindow() {
        long window = Minecraft.getInstance().getWindow().getWindow();
        if (GLFW.glfwGetWindowAttrib(window, GLFW.GLFW_ICONIFIED) == GLFW.GLFW_TRUE) {
            GLFW.glfwRestoreWindow(window);
            waitTicks = Math.max(waitTicks, 10);
            log("window restored from the taskbar");
        }
    }

    private static void run(Minecraft mc, String line) throws Exception {
        String[] p = line.split("\\s+", 2);
        String op = p[0].toLowerCase(Locale.ROOT);
        String arg = p.length > 1 ? p[1] : "";
        String[] a = arg.isEmpty() ? new String[0] : arg.split("\\s+");
        long window = mc.getWindow().getWindow();
        switch (op) {
            case "newworld" -> newWorld(mc, line, arg);
            case "waitworld" -> waitWorld = true;
            case "wait" -> waitTicks = Integer.parseInt(a[0]);
            case "cmd" -> mc.player.connection.sendCommand(arg.startsWith("/") ? arg.substring(1) : arg);
            case "chat" -> mc.player.connection.sendChat(arg);
            case "look" -> {
                mc.player.setYRot(Float.parseFloat(a[0]));
                mc.player.setXRot(Float.parseFloat(a[1]));
                mc.player.yRotO = mc.player.getYRot();
                mc.player.xRotO = mc.player.getXRot();
            }
            case "turn" -> mc.player.turn(Double.parseDouble(a[0]) / 0.15, Double.parseDouble(a[1]) / 0.15);
            case "move" -> moveTo(mc, window, Double.parseDouble(a[0]), Double.parseDouble(a[1]));
            case "click" -> {
                if (a.length >= 3)
                    moveTo(mc, window, Double.parseDouble(a[1]), Double.parseDouble(a[2]));
                int b = button(a[0]);
                onPress.invoke(mc.mouseHandler, window, b, GLFW.GLFW_PRESS, 0);
                nextTick = () -> invoke(onPress, mc.mouseHandler, window, b, GLFW.GLFW_RELEASE, 0);
            }
            case "mousedown" -> onPress.invoke(mc.mouseHandler, window, button(a[0]), GLFW.GLFW_PRESS, 0);
            case "mouseup" -> onPress.invoke(mc.mouseHandler, window, button(a[0]), GLFW.GLFW_RELEASE, 0);
            case "scroll" -> onScroll.invoke(mc.mouseHandler, window, 0.0, Double.parseDouble(a[0]));
            case "key" -> {
                int k = key(a[0]);
                ScriptedKeys.HELD.add(k);
                mc.keyboardHandler.keyPress(window, k, 0, GLFW.GLFW_PRESS, 0);
                nextTick = () -> {
                    ScriptedKeys.HELD.remove(k);
                    mc.keyboardHandler.keyPress(window, k, 0, GLFW.GLFW_RELEASE, 0);
                };
            }
            case "keydown" -> {
                ScriptedKeys.HELD.add(key(a[0]));
                mc.keyboardHandler.keyPress(window, key(a[0]), 0, GLFW.GLFW_PRESS, 0);
            }
            case "keyup" -> {
                ScriptedKeys.HELD.remove(key(a[0]));
                mc.keyboardHandler.keyPress(window, key(a[0]), 0, GLFW.GLFW_RELEASE, 0);
            }
            case "clearchat" -> mc.gui.getChat().clearMessages(false);
            case "hud" -> mc.options.hideGui = a[0].equalsIgnoreCase("off");
            case "type" -> arg.codePoints().forEach(c -> invoke(charTyped, mc.keyboardHandler, window, c, 0));
            case "screenshot" -> Screenshot.grab(mc.gameDirectory, a[0] + ".png", mc.getMainRenderTarget(),
                    msg -> log("screenshot: " + msg.getString()));
            case "state" -> log(state(mc));
            case "blocks" -> blocks(mc, a);
            case "entities" -> entities(mc, a);
            case "shape" -> {
                BlockPos pos = new BlockPos(Integer.parseInt(a[0]), Integer.parseInt(a[1]), Integer.parseInt(a[2]));
                var client = mc.level.getBlockState(pos).getCollisionShape(mc.level, pos);
                var server = mc.getSingleplayerServer() == null ? null
                    : mc.getSingleplayerServer().getLevel(mc.level.dimension()).getBlockState(pos)
                        .getCollisionShape(mc.getSingleplayerServer().getLevel(mc.level.dimension()), pos);
                log("shape client " + (client.isEmpty() ? "empty" : client.bounds()) + " server "
                    + (server == null || server.isEmpty() ? "empty" : server.bounds()));
            }
            default -> log("ERROR unknown command " + op);
        }
    }

    private static void newWorld(Minecraft mc, String line, String name) throws Exception {
        if (mc.level != null && mc.screen == null) {
            // leave the open world like the pause menu does, saving it
            mc.level.disconnect();
            if (mc.isLocalServer())
                mc.disconnect(new GenericMessageScreen(Component.translatable("menu.savingLevel")));
            else
                mc.disconnect();
            mc.setScreen(new TitleScreen());
        }
        if (mc.getOverlay() != null || mc.level != null || mc.screen instanceof CreateWorldScreen) {
            // still starting up or leaving a world: try again a bit later
            QUEUE.addFirst(line);
            retrying = true;
            waitTicks = 10;
            return;
        }
        CreateWorldScreen.openFresh(mc, mc.screen);
        if (!(mc.screen instanceof CreateWorldScreen screen))
            throw new IllegalStateException("the Create World screen did not open");
        WorldCreationUiState ui = screen.getUiState();
        ui.setName(name.isBlank() ? "Test" : name);
        ui.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
        ui.setAllowCommands(true);
        ui.setDifficulty(Difficulty.PEACEFUL);
        ui.setGenerateStructures(false);
        ui.setBonusChest(false);
        ui.setWorldType(ui.getNormalPresetList().stream()
                .filter(t -> t.preset() != null && t.preset().is(WorldPresets.FLAT))
                .findFirst().orElseThrow(() -> new IllegalStateException("no superflat preset")));
        log("creating world \"" + ui.getName() + "\" in saves/" + ui.getTargetFolder());
        Method create = CreateWorldScreen.class.getDeclaredMethod("onCreate");
        create.setAccessible(true);
        create.invoke(screen);
        waitWorld = true;
        freshWorld = true;
    }

    /** The files of a clip and its pauses, e.g. "gongy/gong.wav, 150 ms, stanice/B.mp3". */
    private static String clip(SpeakerSequencePayload.Clip clip) {
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < clip.paths().size(); i++) {
            String path = clip.paths().get(i);
            parts.add(path.isEmpty() ? clip.pauses().get(i) + " ms" : path);
        }
        return String.join(", ", parts);
    }

    private static void moveTo(Minecraft mc, long window, double x, double y) throws Exception {
        onMove.invoke(mc.mouseHandler, window, x, y);
        // a screen sees the move when movement is handled, which only happens while the window has focus
        if (mc.screen != null && !mc.isWindowActive()) {
            double gx = x * mc.getWindow().getGuiScaledWidth() / mc.getWindow().getScreenWidth();
            double gy = y * mc.getWindow().getGuiScaledHeight() / mc.getWindow().getScreenHeight();
            mc.screen.mouseMoved(gx, gy);
        }
    }

    private static int button(String name) {
        return switch (name.toLowerCase(Locale.ROOT)) {
            case "left" -> GLFW.GLFW_MOUSE_BUTTON_LEFT;
            case "right" -> GLFW.GLFW_MOUSE_BUTTON_RIGHT;
            case "middle" -> GLFW.GLFW_MOUSE_BUTTON_MIDDLE;
            default -> throw new IllegalArgumentException("mouse button " + name);
        };
    }

    private static int key(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        InputConstants.Key key = InputConstants.getKey(n.startsWith("key.") ? n : "key.keyboard." + n);
        if (key == InputConstants.UNKNOWN)
            throw new IllegalArgumentException("key " + name);
        return key.getValue();
    }

    private static void blocks(Minecraft mc, String[] a) {
        int x1 = Integer.parseInt(a[0]), y1 = Integer.parseInt(a[1]), z1 = Integer.parseInt(a[2]);
        int x2 = Integer.parseInt(a[3]), y2 = Integer.parseInt(a[4]), z2 = Integer.parseInt(a[5]);
        StringBuilder out = new StringBuilder();
        for (BlockPos pos : BlockPos.betweenClosed(Math.min(x1, x2), Math.min(y1, y2), Math.min(z1, z2),
            Math.max(x1, x2), Math.max(y1, y2), Math.max(z1, z2))) {
            BlockState state = mc.level.getBlockState(pos);
            if (state.isAir() || state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.DIRT) || state.is(Blocks.BEDROCK))
                continue;
            out.append("block ").append(pos.getX()).append(' ').append(pos.getY()).append(' ').append(pos.getZ())
                .append(' ').append(BlockStateParser.serialize(state)).append('\n');
        }
        log(out.isEmpty() ? "no blocks" : out.toString().stripTrailing());
    }

    private static void entities(Minecraft mc, String[] a) {
        AABB box = new AABB(Double.parseDouble(a[0]), Double.parseDouble(a[1]), Double.parseDouble(a[2]),
            Double.parseDouble(a[3]) + 1, Double.parseDouble(a[4]) + 1, Double.parseDouble(a[5]) + 1);
        StringBuilder out = new StringBuilder();
        for (Entity e : mc.level.getEntities((Entity) null, box, e -> true)) {
            AABB b = e.getBoundingBox();
            out.append(String.format(Locale.ROOT, "entity %s pos %.2f %.2f %.2f box %.2f %.2f %.2f .. %.2f %.2f %.2f%n",
                BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()), e.getX(), e.getY(), e.getZ(),
                b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ));
        }
        log(out.isEmpty() ? "no entities" : out.toString().stripTrailing());
    }

    private static String state(Minecraft mc) {
        StringBuilder s = new StringBuilder();
        if (mc.player != null) {
            var pl = mc.player;
            s.append(String.format(Locale.ROOT, "pos %.2f %.2f %.2f  look %.1f %.1f  hand %s  slot %d",
                    pl.getX(), pl.getY(), pl.getZ(), pl.getYRot(), pl.getXRot(),
                    pl.getMainHandItem(), pl.getInventory().selected));
            if (pl.getVehicle() != null)
                s.append("  riding ").append(pl.getVehicle().getType().toShortString());
        }
        s.append("  screen ").append(mc.screen == null ? "none" : mc.screen.getClass().getName());
        s.append(String.format(Locale.ROOT, "  window %dx%d gui %dx%d focused %s",
                mc.getWindow().getScreenWidth(), mc.getWindow().getScreenHeight(),
                mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight(), mc.isWindowActive()));
        HitResult hit = mc.hitResult;
        if (hit instanceof BlockHitResult b && hit.getType() == HitResult.Type.BLOCK && mc.level != null)
            s.append("  aim ").append(b.getBlockPos().toShortString()).append(' ').append(b.getDirection())
                    .append(' ').append(mc.level.getBlockState(b.getBlockPos()));
        else if (hit instanceof EntityHitResult e)
            s.append("  aim entity ").append(e.getEntity());
        return s.toString();
    }

    private static void invoke(Method m, Object target, Object... args) {
        try {
            m.invoke(target, args);
        } catch (ReflectiveOperationException e) {
            log("ERROR " + e);
        }
    }

    private static void log(String text) {
        try {
            Files.writeString(dir.resolve("result.txt"), text + "\n", StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            RailwaysUnlimited.LOGGER.warn("Test bridge: cannot write result", e);
        }
    }
}
