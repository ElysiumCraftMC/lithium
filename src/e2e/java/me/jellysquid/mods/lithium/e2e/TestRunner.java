package me.jellysquid.mods.lithium.e2e;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.GameRules;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public class TestRunner {
    private static final Logger LOGGER = LogManager.getLogger("lithium-e2e");
    private static final int START_TICK = 100;
    private static final int SPACING = 48;
    private static final int COLUMNS = 5;

    private record Running(String name, TestContext context) {
    }

    private static final List<Running> RUNNING = new ArrayList<>();
    private static final Map<String, Consumer<TestContext>> PARALLEL = new LinkedHashMap<>();
    /**
     * Scenarios that affect the whole world, so nothing else can run at the same time.
     */
    private static final Map<String, Consumer<TestContext>> EXCLUSIVE = new LinkedHashMap<>();
    private static final List<String> FAILED = new ArrayList<>();
    private static int ticks = 0;
    private static int total = 0;

    public static void tick(MinecraftServer server) {
        ticks++;
        if (ticks == 1) {
            server.getGameRules().get(GameRules.DO_MOB_SPAWNING).set(false, server);
            if (Boolean.getBoolean("lithium.e2e.bench")) {
                Benchmarks.register(EXCLUSIVE);
            } else {
                BlockScenarios.register(PARALLEL, EXCLUSIVE);
                EntityScenarios.register(PARALLEL, EXCLUSIVE);
                WorldScenarios.register(PARALLEL, EXCLUSIVE);
                OptimizationScenarios.register(PARALLEL, EXCLUSIVE);
            }
            total = PARALLEL.size() + EXCLUSIVE.size();
            //Entities spawned before the chunks are entity ticking would be unloaded, so load the chunks long before the first scenario
            for (int i = 0; i < total; i++) {
                loadChunks(server.getOverworld(), getOrigin(i));
            }
        }
        if (ticks < START_TICK) {
            return;
        }
        if (ticks == START_TICK) {
            PARALLEL.forEach((name, scenario) -> start(server, name, scenario));
            return;
        }

        for (Iterator<Running> iterator = RUNNING.iterator(); iterator.hasNext(); ) {
            Running running = iterator.next();
            TestContext context = running.context;
            context.age++;
            TestContext.Action action = context.actions.remove(context.age);
            try {
                if (action != null) {
                    action.run();
                }
            } catch (Throwable t) {
                fail(running.name, t);
                iterator.remove();
                continue;
            }
            if (context.actions.isEmpty()) {
                LOGGER.info("PASS {}", running.name);
                iterator.remove();
            }
        }

        if (RUNNING.isEmpty()) {
            if (!EXCLUSIVE.isEmpty()) {
                String name = EXCLUSIVE.keySet().iterator().next();
                start(server, name, EXCLUSIVE.remove(name));
                return;
            }
            LOGGER.info("DONE {} of {} scenarios passed, failed: {}", total - FAILED.size(), total, FAILED);
            if (FAILED.isEmpty()) {
                try {
                    //Crashed servers also exit with exit code 0, so the build checks for this file
                    Files.writeString(Path.of("e2e-passed"), String.valueOf(total));
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
                server.stop(false);
            } else {
                Runtime.getRuntime().halt(1);
            }
            ticks = Integer.MIN_VALUE;
        }
    }

    private static int started = 0;

    private static BlockPos getOrigin(int index) {
        return new BlockPos((index % COLUMNS - COLUMNS / 2) * SPACING, 0, (index / COLUMNS - COLUMNS / 2) * SPACING);
    }

    private static void loadChunks(ServerWorld world, BlockPos origin) {
        ChunkPos center = new ChunkPos(origin);
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                world.setChunkForced(center.x + x, center.z + z, true);
            }
        }
    }

    private static void start(MinecraftServer server, String name, Consumer<TestContext> scenario) {
        TestContext context = new TestContext(server.getOverworld(), getOrigin(started++));
        try {
            scenario.accept(context);
            RUNNING.add(new Running(name, context));
        } catch (Throwable t) {
            fail(name, t);
        }
    }

    private static void fail(String name, Throwable t) {
        FAILED.add(name);
        LOGGER.error("FAIL " + name, t);
    }
}
