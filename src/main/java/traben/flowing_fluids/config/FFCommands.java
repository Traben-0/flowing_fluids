package traben.flowing_fluids.config;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.LiteralMessage;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.datafixers.util.Pair;
import it.unimi.dsi.fastutil.booleans.BooleanConsumer;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.blocks.BlockStateArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import traben.flowing_fluids.FFFluidUtils;
import traben.flowing_fluids.FFRiverFlow;
import traben.flowing_fluids.FlowingFluids;
import traben.flowing_fluids.PlugTimer;
import traben.flowing_fluids.PlugWaterFeature;
import traben.flowing_fluids.RiverFlowTimer;
import traben.flowing_fluids.config.auto_perf.FFAutoPerformance;
import traben.flowing_fluids.config.auto_perf.PerformanceMetric;

import java.util.HashSet;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * The {@code /flowing_fluids} command tree, the in-game way to view and change every setting.
 * <p>
 * Running any command without its argument explains it and shows its current value. Changing a value saves the
 * config and syncs it to every connected client. Only operators with owner level permission, or the owner of a
 * singleplayer world even without cheats, can use them, see {@link #canUseCommands}.
 */
public class FFCommands {
    /**
     * Finishes a command that changed the config: saves it, sends it to every player, updates river currents to the new
     * settings, and replies with the text, noting that auto performance may override performance settings.
     *
     * @return 1, the command's success result
     */
    private static int messageAndSaveConfig(CommandContext<CommandSourceStack> context, String text) {
        if (FlowingFluids.config.autoPerformanceMode.enabled()) {
            text = text + "\n-------\n[NOTE]: Auto performance handling is enabled, so performance related settings may be changed automatically based on server performance.";
        }
        FlowingFluids.saveConfig();
        var server = context.getSource().getServer();
        server.getPlayerList().getPlayers().forEach(FlowingFluids::sendConfigToClient);
        // after the config sync, so clients know river currents are enabled before any resent data arrives
        FFRiverFlow.onServerConfigChanged(server);
        return message(context, text);
    }

    /**
     * Replies to the command's source with the text, under a grey echo of the command that was run.
     *
     * @return 1, the command's success result
     */
    private static int message(CommandContext<CommandSourceStack> context, String text) {
        //always executed server side
        String inputCommand = context.getInput();
        context.getSource().sendSystemMessage(Component.literal("\n§7§o/" + inputCommand + "§r\n" + text + "\n§7_____________________________"));
        return 1;
    }

    /** A command for a chance setting from 0 to 1, see {@link #floatCommand}. */
    private static  LiteralArgumentBuilder<CommandSourceStack> floatChanceCommand(String name, String description, Consumer<Float> setter, Supplier<Float> getter) {
        return floatCommand(name, description, "chance", 0, 1, setter, getter);
    }

    /**
     * A command for a float setting: without an argument it shows the description and current value, with one in the
     * range it sets the value and saves the config.
     */
    private static  LiteralArgumentBuilder<CommandSourceStack> floatCommand(String name, String description, String argName, float min, float max, Consumer<Float> setter, Supplier<Float> getter) {
        return Commands.literal(name)
                .executes(cont -> message(cont, description + "\nCurrent value of " + name + " = " + getter.get()))
                .then(Commands.argument(argName, floatArg(min, max))
                        .executes(cont -> {
                            setter.accept(cont.getArgument(argName, Float.class));
                            return messageAndSaveConfig(cont, name + " set to " + getter.get());
                        })
                );
    }

    /**
     * A command for an int setting: without an argument it shows the description and current value, with one in the range
     * it sets the value and saves the config.
     */
    private static  LiteralArgumentBuilder<CommandSourceStack> intCommand(String name, String description, String argName, int min, int max, Consumer<Integer> setter, Supplier<Integer> getter) {
        return Commands.literal(name)
                .executes(cont -> message(cont, description + "\nCurrent value of " + name + " = " + getter.get()))
                .then(Commands.argument(argName, intArg(min, max))
                        .executes(cont -> {
                            setter.accept(cont.getArgument(argName, Integer.class));
                            return messageAndSaveConfig(cont, name + " set to " + getter.get());
                        })
                );
    }

    /** A command for an on or off setting, with generic messages, see the overload taking messages. */
    private static LiteralArgumentBuilder<CommandSourceStack> booleanCommand(String name, String description, BooleanConsumer setter, BooleanSupplier getter) {
        return booleanCommand(name, description, name + " setting is now: On.", name + " setting is now: Off.", setter, getter);
    }

    /**
     * A command for an on or off setting: without an argument it shows the description and current value, the {@code on}
     * and {@code off} sub commands set it, reply with the matching message and save the config.
     */
    private static LiteralArgumentBuilder<CommandSourceStack> booleanCommand(String name, String description, String messageOn, String messageOff, BooleanConsumer setter, BooleanSupplier getter) {
        return Commands.literal(name)
                .executes(cont -> message(cont, description + "\n" + name + " is currently set to: " + (getter.getAsBoolean() ? "on" : "off")))
                .then(Commands.literal("on")
                        .executes(cont -> {
                            setter.accept(true);
                            return messageAndSaveConfig(cont, messageOn);
                        })
                ).then(Commands.literal("off")
                        .executes(cont -> {
                            setter.accept(false);
                            return messageAndSaveConfig(cont, messageOff);
                        })
                );
    }

    /**
     * A command for an enum setting, with one sub command per option, named by the enum value in lower case, which sets
     * it, replies with the option's message and saves the config.
     *
     * @param options each selectable enum value and the message shown when it is chosen
     */
    @SafeVarargs
    private static <E extends Enum<E>> LiteralArgumentBuilder<CommandSourceStack> enumCommand(String name, String description, Consumer<E> setter, Supplier<E> getter, Pair<E, String>... options) {
        var command = Commands.literal(name)
                .executes(cont -> message(cont, description + "\n" + name + " is currently set to: " + getter.get().toString().toLowerCase()));

        for (var option : options) {
            String message = option.getSecond();
            E enumVal = option.getFirst();
            command.then(Commands.literal(enumVal.toString().toLowerCase())
                    .executes(cont -> {
                        setter.accept(enumVal);
                        return messageAndSaveConfig(cont, message);
                    })
            );
        }
        return command;
    }


    /**
     * The {@code performance_and_presets} commands: the automatic performance handling settings, and one sub command per
     * registered {@link FFConfigPreset}, which explains or applies it. Changing the auto performance mode clears the
     * performance statistics and restarts at full speed.
     */
    public static LiteralArgumentBuilder<CommandSourceStack> presets() {
        var all = Commands.literal("performance_and_presets")
                .then(Commands.literal("automatic_performance_handling")
                        .then(enumCommand("mode",
                                        """
                                                When enabled this will automatically adjust performance settings on the fly based on server performance.
                                                OFF: Disables auto performance handling.
                                                HIGH_QUALITY_DEFAULT: Uses high quality (default) flow settings but will slow down tick rates as the server lags.
                                                MEDIUM_QUALITY: Uses lower quality fluid flow settings and will slow down tick rates as the server lags.
                                                LOW_QUALITY: Uses really low quality fluid flow settings and will slow down tick rates as the server lags.
                                                To manually use these settings without auto tweaking, turn this off and use the presets command instead.""",
                                        a -> {
                                            try {
                                                if (a != FlowingFluids.config.autoPerformanceMode) PerformanceMetric.resetMetrics();
                                                FlowingFluids.config.autoPerformanceMode = a;
                                                FFAutoPerformance.resetAuto();
                                            } catch (Exception e) {
                                                FlowingFluids.error("Error while setting auto performance mode");
                                                e.printStackTrace();
                                            }
                                        },
                                        () -> FlowingFluids.config.autoPerformanceMode,
                                        Pair.of(FFConfig.AutoPerformance.OFF, "Auto performance handling is now OFF."),
                                        Pair.of(FFConfig.AutoPerformance.HIGH_QUALITY_DEFAULT, "Auto performance handling is now set to HIGH_QUALITY_DEFAULT."),
                                        Pair.of(FFConfig.AutoPerformance.MEDIUM_QUALITY, "Auto performance handling is now set to MEDIUM_QUALITY."),
                                        Pair.of(FFConfig.AutoPerformance.LOW_QUALITY, "Auto performance handling is now set to LOW_QUALITY.")
                                )
                        ).then(intCommand("update_interval_seconds",
                                "Sets the interval in seconds at which server performance is checked and settings adjusted if needed.\nDefault is " + new FFConfig().autoPerformanceUpdateRateSeconds + " seconds.",
                                "seconds", 3, 3600,
                                a -> FlowingFluids.config.autoPerformanceUpdateRateSeconds = a,
                                () -> FlowingFluids.config.autoPerformanceUpdateRateSeconds
                                )
                        ).then(floatCommand("mspt_leniency",
                                        "(Advanced) this controls how lenient the auto performance handling is when considering whether or not to slow down fluid flow rates." +
                                                "\nIf set to 1 then the auto performance handler will apply only when the server exceeds the ideal maximum mspt (typically 50)." +
                                                "\nIf set to 2 then the auto performance handler will apply only when the server is running at double the ideal maximum mspt (typically 100)." +
                                                "\nHigher values make the auto performance handler less responsive to lag spikes which you might want with heavy modpack servers." +
                                                "\nValues below 1 are only really needed if you want to be preventative about going over the ideal maximum mspt." +
                                                "\nDefault is " + new FFConfig().autoPerformanceMSPTargetMultiplier + ". Must be between 0.5 and 5.",
                                        "multiplier", 0.5f, 5f,
                                        a -> FlowingFluids.config.autoPerformanceMSPTargetMultiplier = a,
                                        () -> FlowingFluids.config.autoPerformanceMSPTargetMultiplier
                                )
                        )
                ).then(booleanCommand("chunk_cached_search_reads",
                        """
                                (Advanced) When on, fluid flow searches read blocks straight from the chunks they have already looked up,
                                rather than looking up the chunk again for every block read. This gives the same results while being faster.
                                Turn this off only if you suspect it conflicts with another mod that changes how blocks are read from the world.
                                Default is on.""",
                        "Fluid flow searches will now read blocks from cached chunks.",
                        "Fluid flow searches will now read every block through the world as normal.",
                        a -> FlowingFluids.config.chunkCachedSearchReads = a,
                        () -> FlowingFluids.config.chunkCachedSearchReads)
                );


        var presets = Commands.literal("presets")
                .executes(cont ->
                    message(cont, "These are simple preset configurations for Flowing Fluids, use these to quickly apply a set of settings suited to a particular playstyle or performance needs."));

        for (FFConfigPreset configPreset : FFConfigPreset.registered) {
            presets.then(Commands.literal(configPreset.commandName.toLowerCase())
                    .executes(cont -> {
                        configPreset.apply(FlowingFluids.config);
                        return messageAndSaveConfig(cont, configPreset.explanation+"\n---------\nApplied the preset: " + configPreset.commandName.toLowerCase());
                    })
                    .then(Commands.literal("explain")
                            .executes(cont -> message(cont, configPreset.explanation))
                    ).then(Commands.literal("apply")
                            .executes(cont -> {
                                configPreset.apply(FlowingFluids.config);
                                return messageAndSaveConfig(cont, configPreset.explanation+"\n---------\nApplied the preset: " + configPreset.commandName.toLowerCase());
                            })
                    )
            );
        }
        return all.then(presets);
    }

    /**
     * The {@code sea_level_override} commands, which change the sea level the mod uses for infinite water biomes, for the
     * current dimension or as a default for all dimensions. Dimension overrides are keyed by the dimension type's hash, so
     * anything changing the dimension's properties also clears its override.
     */
    public static LiteralArgumentBuilder<CommandSourceStack> seaLevelOverrides() {
        return Commands.literal("sea_level_override")
                .executes(cont -> message(cont, "Allows overriding the current dimensions sea level as seen by the Flowing Fluids mod"))
                .then(Commands.literal("check_vanilla")
                        .executes(cont -> {
                            var level = cont.getSource().getLevel();
                            return message(cont, "The vanilla sea level as seen by Flowing Fluids for this dimension is " + level.getSeaLevel() + ".");
                        })
                ).then(Commands.literal("check_overrides")
                        .executes(cont -> {
                            var level = cont.getSource().getLevel();
                            int override = FlowingFluids.config.dimensionSeaLevelOverrides.getOrDefault(level.dimensionType().hashCode(), Integer.MIN_VALUE);
                            return message(cont, "The sea level override as seen by Flowing Fluids for this dimension is " + (override == Integer.MIN_VALUE ? "NONE" : override) + ". And for the default override it is set to: " + (FlowingFluids.config.defaultSeaLevelOverride == Integer.MIN_VALUE ? "NONE" : FlowingFluids.config.defaultSeaLevelOverride) + ".");
                        })
                ).then(Commands.literal("set_dimension_override")
                        .then(Commands.argument("level", intArg(-999999, 999999))
                            .executes(cont -> {
                                int override = cont.getArgument("level", Integer.class);
                                FlowingFluids.config.dimensionSeaLevelOverrides.put(cont.getSource().getLevel().dimensionType().hashCode(), override);
                                return messageAndSaveConfig(cont, "The sea level override for this dimension is now set to " + override + ". Warning! mod or datapack changes that alter dimension properties will unset this...");
                            })
                        )
                ).then(Commands.literal("clear_dimension_override")
                        .executes(cont -> {
                            FlowingFluids.config.dimensionSeaLevelOverrides.remove(cont.getSource().getLevel().dimensionType().hashCode());
                            return messageAndSaveConfig(cont, "The sea level override for this dimension has been removed.");
                        })
                ).then(Commands.literal("set_default_override")
                        .then(Commands.argument("level", intArg(-999999, 999999))
                            .executes(cont -> {
                                int override = cont.getArgument("level", Integer.class);
                                FlowingFluids.config.defaultSeaLevelOverride = override;
                                return messageAndSaveConfig(cont, "The default sea level override is now set to " + override + ".");
                            })
                        )
                ).then(Commands.literal("clear_default_override")
                        .executes(cont -> {
                            FlowingFluids.config.defaultSeaLevelOverride = Integer.MIN_VALUE;
                            return messageAndSaveConfig(cont, "The default sea level override has been removed.");
                        })
                );
    }


    /**
     * The {@code ignored_fluids} commands, which list, add to and remove from the fluids the mod leaves to vanilla. A
     * fluid is given as its block, e.g. {@code minecraft:water}, and both its source and flowing variant are added or
     * removed.
     */
    public static LiteralArgumentBuilder<CommandSourceStack> ignoreList(CommandBuildContext commandBuildContext) {
        return Commands.literal("ignored_fluids")
                .executes(cont -> message(cont, "Control which fluids do or do not get affected by this mod."))
                .then(Commands.literal("list")
                        .executes(cont -> message(cont, "The following fluids are currently ignored by Flowing Fluids: " + FlowingFluids.config.fluidBlacklist))
                )
                .then(Commands.literal("list_all_fluid_names")
                        .executes(cont -> message(cont, "This is a list of all registered fluids as Flowing Fluids knows them: " +
                                BuiltInRegistries.FLUID.stream().map(fluid -> BuiltInRegistries.FLUID.getKey(fluid).toString()).collect(Collectors.toCollection(HashSet::new))))
                )
                .then(Commands.literal("add")
                        .then(Commands.argument("fluid", BlockStateArgument.block(
                                //#if MC < 26.4
                                commandBuildContext
                                //#endif
                        ))
                                .executes(cont -> {
                                    var fluidState = BlockStateArgument.getBlock(cont, "fluid").getState().getFluidState();
                                    if (fluidState.isEmpty() || !(fluidState.getType() instanceof FlowingFluid flows)) {
                                        throw notFluidException.create();
                                    }
                                    String source = BuiltInRegistries.FLUID.getKey(FFFluidUtils.sourceOf(flows)).toString();
                                    FlowingFluids.config.fluidBlacklist.add(source);
                                    String flowing = BuiltInRegistries.FLUID.getKey(FFFluidUtils.flowingOf(flows)).toString();
                                    FlowingFluids.config.fluidBlacklist.add(flowing);
                                    return messageAndSaveConfig(cont, "Added the fluids " + source + " and " + flowing + " to the ignored fluids list. The list is now: " + FlowingFluids.config.fluidBlacklist);
                                })
                        )
                )
                .then(Commands.literal("remove")
                        .then(Commands.argument("fluid", BlockStateArgument.block(
                                //#if MC < 26.4
                                commandBuildContext
                                //#endif
                        ))
                                .executes(cont -> {
                                    var fluidState = BlockStateArgument.getBlock(cont, "fluid").getState().getFluidState();
                                    if (fluidState.isEmpty() || !(fluidState.getType() instanceof FlowingFluid flows)) {
                                        throw notFluidException.create();
                                    }
                                    String source = BuiltInRegistries.FLUID.getKey(FFFluidUtils.sourceOf(flows)).toString();
                                    FlowingFluids.config.fluidBlacklist.remove(source);
                                    String flowing = BuiltInRegistries.FLUID.getKey(FFFluidUtils.flowingOf(flows)).toString();
                                    FlowingFluids.config.fluidBlacklist.remove(flowing);
                                    return messageAndSaveConfig(cont, "Removed the fluids " + source + " and " + flowing + " from the ignored fluids list. The list is now: " + FlowingFluids.config.fluidBlacklist);
                                })
                        )
                );
    }

    /**
     * The {@code ~debug} commands, for testing and diagnosing the mod: logging, the water level tint, freezing all fluid
     * updates, timing world gen plugging and river currents, draining fluid around the player, plugging or force ticking
     * all fluids in nearby chunks, and reporting auto performance statistics.
     */
    public static LiteralArgumentBuilder<CommandSourceStack> debug(CommandBuildContext commandBuildContext) {
        return Commands.literal("~debug").executes(cont -> message(cont, "Debug commands you probably don't need these."))
                .then(booleanCommand("random_ticks_printing",
                        "Enables or disables printing of random tick events, this will spam your log with every random tick event that happens.",
                        "Random ticks printing is now enabled.",
                        "Random ticks printing is now disabled.",
                        a -> FlowingFluids.config.printRandomTicks = a, () -> FlowingFluids.config.printRandomTicks)

                ).then(booleanCommand("water_level_tinting",
                        "Enables or disables water level tinting, this will make water change colour based on its level.",
                        "water_level_tinting is now enabled.",
                        "water_level_tinting is now disabled.",
                        a -> FlowingFluids.config.debugWaterLevelColours = a, () -> FlowingFluids.config.debugWaterLevelColours)
                ).then(Commands.literal("kill_all_current_fluid_updates")
                        .executes(cont -> {
                            FlowingFluids.debug_killFluidUpdatesUntilTime = System.currentTimeMillis() + 3000;
                            return message(cont, "All fluid flowing ticks will be ignored and allowed to freeze in place over the next 3 seconds.\nAll fluids that are loaded and ticking during this time will completely stop updating and freeze in place until the next time they get updated.\n You may use the debug command \"surround_all_fluids_in_nearby_chunks_with_blocks\" to surround all these frozen fluids with appropriate blocks to prevent further flow.");
                        })
                ).then(Commands.literal("how_many_fluids_plugged_in_world_gen_this_session")
                        .executes(cont ->
                                message(cont, FlowingFluids.waterPluggedThisSession.get() + " fluids have been plugged during world gen this session."))
                ).then(Commands.literal("world_gen_plug_timer")
                        .executes(cont -> message(cont, """
                                Times the fluid plugging done during world gen, to measure its cost. Results are summed across all world gen threads.
                                "on" clears previous results and starts timing, "off" stops timing and keeps the results, "reset" clears them.
                                Use "results" to see them. This setting resets when the game restarts.
                                The timer is currently:\s""" + (PlugTimer.enabled ? "on" : "off")))
                        .then(Commands.literal("on")
                                .executes(cont -> {
                                    PlugTimer.reset();
                                    PlugTimer.enabled = true;
                                    return message(cont, "World gen plug timer is now on. Generate new chunks, then use \"world_gen_plug_timer results\".");
                                })
                        ).then(Commands.literal("off")
                                .executes(cont -> {
                                    PlugTimer.enabled = false;
                                    return message(cont, "World gen plug timer is now off.\n" + PlugTimer.results());
                                })
                        ).then(Commands.literal("reset")
                                .executes(cont -> {
                                    PlugTimer.reset();
                                    return message(cont, "World gen plug timer results have been cleared.");
                                })
                        ).then(Commands.literal("results")
                                .executes(cont -> message(cont, PlugTimer.results()))
                        )
                ).then(Commands.literal("river_flow_timer")
                        .executes(cont -> message(cont, """
                                Times the river current calculations, to measure their cost. Results are summed across world gen, background and main threads.
                                "on" clears previous results and starts timing, "off" stops timing and keeps the results, "reset" clears them.
                                Use "results" to see them. While on, chunks ruled out by the cheap noise test are double checked against the biomes, which costs extra.
                                This setting resets when the game restarts.
                                The timer is currently:\s""" + (RiverFlowTimer.enabled ? "on" : "off")))
                        .then(Commands.literal("on")
                                .executes(cont -> {
                                    RiverFlowTimer.reset();
                                    RiverFlowTimer.enabled = true;
                                    return message(cont, "River flow timer is now on. Load new chunks, ideally fresh terrain with rivers, then use \"river_flow_timer results\".");
                                })
                        ).then(Commands.literal("off")
                                .executes(cont -> {
                                    RiverFlowTimer.enabled = false;
                                    return message(cont, "River flow timer is now off.\n" + RiverFlowTimer.results());
                                })
                        ).then(Commands.literal("reset")
                                .executes(cont -> {
                                    RiverFlowTimer.reset();
                                    return message(cont, "River flow timer results have been cleared.");
                                })
                        ).then(Commands.literal("results")
                                .executes(cont -> message(cont, RiverFlowTimer.results()))
                        )
                ).then(Commands.literal("super_sponge_at_me")
                        .executes(cont -> {
                            int drained = superSponge(cont.getSource().getLevel(), BlockPos.containing(cont.getSource().getPosition()), Fluids.WATER);
                            return message(cont, drained + " blocks of water have been drained.");
                        })
                        .then(Commands.argument("fluid", BlockStateArgument.block(
                                //#if MC < 26.4
                                commandBuildContext
                                //#endif
                        ))
                                .executes(cont -> {
                                            var fluidState = BlockStateArgument.getBlock(cont, "fluid").getState().getFluidState();
                                            if (fluidState.isEmpty() || !(fluidState.getType() instanceof FlowingFluid flows)) {
                                                throw notFluidException.create();
                                            }
                                            int drained = superSponge(cont.getSource().getLevel(), BlockPos.containing(cont.getSource().getPosition()), flows);
                                            return message(cont, drained + " blocks of " + FFFluidUtils.sourceOf(flows).defaultFluidState().createLegacyBlock().getBlock().getName().getString() +" have been drained.");
                                        }
                                )
                        )
                ).then(booleanCommand("announce_world_gen_actions",
                        "Enables or disables world gen action announcements, this will spam your log with every world gen action that happens because of this mod, including the location of this action (E.G. the plug fluids during world gen feature).",
                        "World gen action announcements are now enabled.",
                        "World gen action announcements are now disabled.",
                        a -> FlowingFluids.config.announceWorldGenActions = a, () -> FlowingFluids.config.announceWorldGenActions)
                ).then(booleanCommand("plug_fluids_with_glowstone",
                        "Enables or disables using glowstone for every block placed by the plug fluids feature (world gen and the surround command), making plugged spots easy to spot. This setting resets when the game restarts.",
                        "Plug fluids feature will now always place glowstone.",
                        "Plug fluids feature will now place normal blocks.",
                        a -> FlowingFluids.debug_plugWithGlowstone = a, () -> FlowingFluids.debug_plugWithGlowstone)
                ).then(Commands.literal("surround_all_fluids_in_nearby_chunks_with_blocks")
                        .executes(cont ->{
                            var level = cont.getSource().getLevel();
                            var pos = cont.getSource().getPosition();
                            var bp = BlockPos.containing(pos);
                            var posChunk = new ChunkPos(bp.getX() >> 4, bp.getZ() >> 4);

                            var dist = level.getServer().getPlayerList().getSimulationDistance();

                            int count = FlowingFluids.waterPluggedThisSession.get();
                            //#if MC >= 26.1
                            //$$ for (int x = posChunk.x()-dist; x <= posChunk.x()+dist; x++) {
                            //$$     for (int z = posChunk.z()-dist; z <= posChunk.z()+dist; z++) {
                            //#else
                            for (int x = posChunk.x-dist; x <= posChunk.x+dist; x++) {
                                for (int z = posChunk.z-dist; z <= posChunk.z+dist; z++) {
                            //#endif
                                    if (level.hasChunk(x, z)) {
                                        PlugWaterFeature.processChunk(level, new ChunkPos(x, z), level.getChunk(x, z));
                                    }
                                }
                            }
                            return message(cont, "All fluids, within "+dist+" chunks of you, have had any fluids that are exposed to air plugged up with appropriate blocks.\n" +
                                    "This will not affect any fluids that are not exposed to air, or are already plugged.\n" +
                                    "This has plugged " + (FlowingFluids.waterPluggedThisSession.get() - count) + " fluids in total.");
                        })
                ).then(Commands.literal("force_tick_all_fluids_in_nearby_chunks")
                        .executes(cont ->{
                            var level = cont.getSource().getLevel();
                            var pos = cont.getSource().getPosition();
                            var bp = BlockPos.containing(pos);
                            var posChunk = new ChunkPos(bp.getX() >> 4, bp.getZ() >> 4);

                            var dist = level.getServer().getPlayerList().getSimulationDistance();
                            var rand = level.getRandom();
                            final AtomicInteger count = new AtomicInteger();
                            //#if MC >= 26.1
                            //$$ for (int x = posChunk.x()-dist; x <= posChunk.x()+dist; x++) {
                            //$$     for (int z = posChunk.z()-dist; z <= posChunk.z()+dist; z++) {
                            //#else
                            for (int x = posChunk.x-dist; x <= posChunk.x+dist; x++) {
                                for (int z = posChunk.z-dist; z <= posChunk.z+dist; z++) {
                            //#endif
                                    if (level.hasChunk(x, z)) {
                                        level.getChunk(x, z).findBlocks(BlockBehaviour.BlockStateBase::liquid,
                                                (blockPos, blockState) -> {
                                                    level.scheduleTick(blockPos, blockState.getFluidState().getType(), 1 + rand.nextInt(200));
                                                    count.incrementAndGet();
                                                });
                                    }
                                }
                            }
                            return message(cont, "All fluids, within "+dist+" chunks of you, have been forcibly added to the tick queue with random intervals over the next 0-10 seconds, EXPECT SOME LAG! Amount force ticked = " + count.get());
                        })
                ).then(Commands.literal("is_infinite_water_biome")
                        .executes(cont ->{
                            var level = cont.getSource().getLevel();
                            var pos = cont.getSource().getPosition();
                            return message(cont, "You are "+
                                    (FFFluidUtils.matchInfiniteBiomes(level.getBiome(BlockPos.containing(pos)))
                                            ? "IN" : "NOT IN") + " an Infinite biome. By default these are: Oceans, Rivers, and Swamps.\n" +
                                    "Mods can add their own via the api but most modded oceans and rivers should be accounted for automatically by this mod.");
                        })
                ).then(Commands.literal("log_auto_performance_report")
                        .executes(cont ->{
                            if (FlowingFluids.config.autoPerformanceMode.enabled()) {
                                FFAutoPerformance.report();
                                return message(cont, "The Flowing Fluids auto performance handler report has been printed to the game log");
                            } else {
                                return message(cont, "Auto performance handling is not currently enabled, there is nothing to report.");
                            }
                        })
                );
    }

    /**
     * The {@code draining_and_filling} commands, for the chances of the random tick interactions that add or remove
     * water: evaporation, rain, infinite biomes, farmland, breeding animals and concrete powder.
     */
    public static LiteralArgumentBuilder<CommandSourceStack> drainAndFill() {
        return Commands.literal("draining_and_filling")
                .executes(commandContext -> message(commandContext, "Set the chances of certain random tick interactions with fluids."))
                .then(floatChanceCommand("water_puddle_evaporation_chance",
                        "Sets the chance of small minimum level water tiles evaporating during random ticks",
                        a -> FlowingFluids.config.evaporationChanceV2 = a,
                        () -> FlowingFluids.config.evaporationChanceV2)
                ).then(floatChanceCommand("water_nether_evaporation_chance",
                        "Sets the chance of any water losing a level during random ticks in the nether",
                        a -> FlowingFluids.config.evaporationNetherChance = a,
                        () -> FlowingFluids.config.evaporationNetherChance)
                ).then(floatChanceCommand("water_rain_refill_chance",
                        "Sets the chance of non-full water tiles increasing their level while its rains and they are open to the sky, during random ticks. This provides access to renewable water given enough time.\nNOTE: this will always be forcibly limited to 1/3rd of the current water_puddle_evaporation_chance setting otherwise water will endlessly fill the world during rain, this does effectively cap this value to 0.33",
                        a -> FlowingFluids.config.rainRefillChance = a,
                        () -> FlowingFluids.config.rainRefillChance)
                ).then(floatChanceCommand("water_infinite_biome_refill_chance",
                        "Sets the chance of non-full water tiles increasing their level within: Oceans, Rivers, and Swamps, during random ticks. Additionally they must have a sky light level higher than 0, and be between y=0 and sea level. This provides time limited access to infinite water within these biomes, granted they are big enough and not drained too quickly",
                        a -> FlowingFluids.config.oceanRiverSwampRefillChance = a,
                        () -> FlowingFluids.config.oceanRiverSwampRefillChance)
                ).then(floatChanceCommand("water_infinite_biome_non_consume_chance",
                        "Sets the chance of water not being consumed when flowing in: Oceans, Rivers, and Swamps. Additionally they must have a sky light level higher than 0, and be between y=0 and sea level. This allows access to infinite water within these biomes",
                        a -> FlowingFluids.config.infiniteWaterBiomeNonConsumeChance = a,
                        () -> FlowingFluids.config.infiniteWaterBiomeNonConsumeChance)
                ).then(floatChanceCommand("water_infinite_biome_surface_drain_chance",
                        "Sets the chance of water being drained into water at sea level when flowing into: Oceans, Rivers, and Swamps. Additionally they must have a sky light level higher than 0. This allows infinte water drainage within these biomes",
                        a -> FlowingFluids.config.infiniteWaterBiomeDrainSurfaceChance = a,
                        () -> FlowingFluids.config.infiniteWaterBiomeDrainSurfaceChance)
                ).then(floatChanceCommand("farm_land_drains_water_chance",
                        "Sets the chance at which a farmland block will consume 1 level of water each time it hydrates. 0 == OFF, 1 == ALWAYS",
                        a -> FlowingFluids.config.farmlandDrainWaterChance = a,
                        () -> FlowingFluids.config.farmlandDrainWaterChance)
                ).then(floatChanceCommand("animal_breeding_drains_water_chance",
                        "Sets the chance at which an animal will consume 1 level of nearby water each time it tries to breed, range 8 blocks, water can be at same level or 1 lower. 0 == OFF, 1 == ALWAYS",
                        a -> FlowingFluids.config.drinkWaterToBreedAnimalChance = a,
                        () -> FlowingFluids.config.drinkWaterToBreedAnimalChance)
                ).then(floatChanceCommand("concrete_powder_drains_water_chance",
                        "Sets the chance at which concrete powder will consume a water level on hardening. 0 == OFF, 1 == ALWAYS",
                        a -> FlowingFluids.config.concreteDrainsWaterChance = a,
                        () -> FlowingFluids.config.concreteDrainsWaterChance)
                ).then(booleanCommand("rain_fills_block_above",
                        "Controls if rain will place new layers of water higher than the previous block of water was.",
                        a -> FlowingFluids.config.rainFillsWaterHigherV2 = a, () -> FlowingFluids.config.rainFillsWaterHigherV2)
                ).then(booleanCommand("only_infinite_biomes_at_sea_level",
                        "Controls if the infinite biome refilling only happens to water at exactly sea level.",
                        a -> FlowingFluids.config.fastBiomeRefillAtSeaLevelOnly = a, () -> FlowingFluids.config.fastBiomeRefillAtSeaLevelOnly)
                );
    }

    /**
     * The {@code create_mod_compat} commands, only registered when Create is loaded: what makes water wheels turn, how long
     * they keep turning after the last flow, and whether pipes use up the fluid they draw.
     */
    public static LiteralArgumentBuilder<CommandSourceStack> create() {
        return Commands.literal("create_mod_compat")
                .executes(commandContext -> message(commandContext, "Settings for Create Mod compatibility, use these to change how fluids interact with Create water wheels and pipes."))
                .then(Commands.literal("info")
                        .executes(c -> message(c, "The Create mod uses water wheels as it's most primitive power source. Flowing Fluids has settings to change how these water wheels get powered due to the additional challenges of the flowing fluids mod interactions with fluids."))
                ).then(intCommand("water_wheel_max_ticks_between_flows",
                                "Controls how many ticks a water wheel will keep spinning after the last fluid to flow past it, this helps with intermittent or slow flows.\nThe default value is 80, min is 20, and the maximum value is 9999.",
                                "ticks", 20, 9999,
                                a -> FlowingFluids.config.create_waterWheelFlowMaxTickInterval = a, () -> FlowingFluids.config.create_waterWheelFlowMaxTickInterval)
                ).then(Commands.literal("water_wheel_requirements")
                        .executes(cont -> message(cont, "Changes how the Create Mod's water wheels interact with fluids, select an mode to get further information. Default is flow_or_river. Water wheel mode is currently set to " + FlowingFluids.config.create_waterWheelMode))
                        .then(Commands.literal("flow")
                                .executes(cont -> {
                                    FlowingFluids.config.create_waterWheelMode = FFConfig.CreateWaterWheelMode.REQUIRE_FLOW;
                                    return messageAndSaveConfig(cont, "Water wheel mode is now set to require flow.\nWater wheels will only spin if the water has a level gradient, which almost always requires the water to be actively flowing.");
                                })
                        ).then(Commands.literal("flow_or_river")
                                .executes(cont -> {
                                    FlowingFluids.config.create_waterWheelMode = FFConfig.CreateWaterWheelMode.REQUIRE_FLOW_OR_RIVER;
                                    return messageAndSaveConfig(cont, "Water wheel mode is now set to require flow or river.\nWater wheels will only spin if the water has a level gradient, which almost always requires the water to be actively flowing, or from the current of river biome water. River currents flow downstream toward the ocean, so the wheel must be placed across the current to spin, and spins with it.");
                                })
                        ).then(Commands.literal("flow_or_river_opposite_spin")
                                .executes(cont -> {
                                    FlowingFluids.config.create_waterWheelMode = FFConfig.CreateWaterWheelMode.REQUIRE_FLOW_OR_RIVER_OPPOSITE;
                                    return messageAndSaveConfig(cont, "Water wheel mode is now set to require flow or river with opposite spin.\nWater wheels will only spin if the water has a level gradient, which almost always requires the water to be actively flowing, or from the current of river biome water. The river current is treated as reversed, flowing upstream, the wheel must still be placed across the current.");
                                })
                        ).then(Commands.literal("fluid")
                                .executes(cont -> {
                                    FlowingFluids.config.create_waterWheelMode = FFConfig.CreateWaterWheelMode.REQUIRE_FLUID;
                                    return messageAndSaveConfig(cont, "Water wheel mode is now set to only require fluid to be present in the checked spaces. Will always spin in the same direction.");
                                })
                        ).then(Commands.literal("fluid_opposite_spin")
                                .executes(cont -> {
                                    FlowingFluids.config.create_waterWheelMode = FFConfig.CreateWaterWheelMode.REQUIRE_FLUID_OPPOSITE;
                                    return messageAndSaveConfig(cont, "Water wheel mode is now set to only require fluid to be present in the checked spaces. Will spin in the opposite direction to the other fluid mode.");
                                })
                        ).then(Commands.literal("full_fluid")
                                .executes(cont -> {
                                    FlowingFluids.config.create_waterWheelMode = FFConfig.CreateWaterWheelMode.REQUIRE_FULL_FLUID;
                                    return messageAndSaveConfig(cont, "Water wheel mode is now set to only require a full 8 levels of fluid to be present in the checked spaces. Will always spin in the same direction.");
                                })
                        ).then(Commands.literal("full_fluid_opposite_spin")
                                .executes(cont -> {
                                    FlowingFluids.config.create_waterWheelMode = FFConfig.CreateWaterWheelMode.REQUIRE_FULL_FLUID_OPPOSITE;
                                    return messageAndSaveConfig(cont, "Water wheel mode is now set to only require a full 8 levels of fluid to be present in the checked spaces. Will spin in the opposite direction to the other full fluid mode.");
                                })
                        ).then(Commands.literal("always")
                                .executes(cont -> {
                                    FlowingFluids.config.create_waterWheelMode = FFConfig.CreateWaterWheelMode.ALWAYS;
                                    return messageAndSaveConfig(cont, "water wheel mode is now set to always spin.\nWater wheels will always spin with max strength regardless of present fluids.");
                                })
                        ).then(Commands.literal("always_opposite_spin")
                                .executes(cont -> {
                                    FlowingFluids.config.create_waterWheelMode = FFConfig.CreateWaterWheelMode.ALWAYS_OPPOSITE;
                                    return messageAndSaveConfig(cont, "water wheel mode is now set to always spin with opposite spin.\nWater wheels will always spin with max strength regardless of present fluids, and will spin in the opposite direction to the other always mode.");
                                })
                        ).then(Commands.literal("river_only")
                                .executes(cont -> {
                                    FlowingFluids.config.create_waterWheelMode = FFConfig.CreateWaterWheelMode.RIVER_ONLY;
                                    return messageAndSaveConfig(cont, "water wheel mode is now set to spin in rivers only.\nWater wheels will only spin from the current of river biome water, which flows downstream toward the ocean. The wheel must be placed across the current to spin, and spins with it.");
                                })
                        ).then(Commands.literal("river_only_opposite_spin")
                                .executes(cont -> {
                                    FlowingFluids.config.create_waterWheelMode = FFConfig.CreateWaterWheelMode.RIVER_ONLY_OPPOSITE;
                                    return messageAndSaveConfig(cont, "water wheel mode is now set to spin in rivers only.\nWater wheels will only spin from the current of river biome water, treated as reversed, flowing upstream. The wheel must be placed across the current.");
                                })
                        )
                ).then(Commands.literal("pipes")
                        .then(booleanCommand("infinite_pipe_fluid_source",
                                "Enables or disables infinite pipe fluid source, if disabled pipes will consume the source fluid block.",
                                "Pipes will now not consume the source fluid block.",
                                "Pipes will now consume the source fluid block.",
                                a -> FlowingFluids.config.create_infinitePipes = a, () -> FlowingFluids.config.create_infinitePipes)
                        ).then(Commands.literal("info")
                                .executes(c -> message(c, "Create mod pipes will draw and place fluids a full block (8 levels of fluid) at a time, drawing it from, or spreading it into, the fluid connected to the pipe's open end. This is required for fluid levels to remain consistent between bucket and other usages, and for Flowing Fluids to be as unobtrusive as possible to the Create mod's inner workings. That being said if you want an easy time of using pipes without worrying about water usage, then enable the infinite pipes setting. You can also disable Create pipes from outputting water blocks in it's own config settings"))
                        )
                );
    }

    /**
     * The {@code terrafirmacraft_mod_compat} commands, only registered when TerraFirmaCraft is loaded: whether any of its
     * compatibility is used, see {@link traben.flowing_fluids.FFTerraFirmaCraft#active}.
     */
    public static LiteralArgumentBuilder<CommandSourceStack> terraFirmaCraft() {
        return Commands.literal("terrafirmacraft_mod_compat")
                .executes(c -> message(c, "Settings for TerraFirmaCraft compatibility, use these to turn how Flowing Fluids interacts with TerraFirmaCraft's fluids and biomes on or off."))
                .then(Commands.literal("info")
                        .executes(c -> message(c, "With TerraFirmaCraft compatibility on, its salt water, spring water, brine and other water like fluids are finite and level out like water, rather than flowing as infinite vanilla fluids. Its salt and spring water also behave as water, refilling and draining in infinite water biomes, filling from rain and evaporating. Its oceans, rivers, shores and salt marshes are infinite water biomes, and full water next to its river water takes on the river's current, so rivers keep turning its water wheels. With it off, all of these behave as they would without Flowing Fluids' TerraFirmaCraft compatibility."))
                ).then(booleanCommand("enabled",
                        "Enables or disables all of Flowing Fluids' TerraFirmaCraft compatibility. Default is on.",
                        "TerraFirmaCraft compatibility is now on, its fluids are finite and its oceans and rivers are infinite water biomes.",
                        "TerraFirmaCraft compatibility is now off, its fluids and biomes behave as they would without it.",
                        a -> FlowingFluids.config.tfc_enableCompat = a, () -> FlowingFluids.config.tfc_enableCompat)
                );
    }

    // from 26.4 commands only take vanilla's own argument types, which wrap brigadier's
    /** An int argument limited to the range. */
    private static com.mojang.brigadier.arguments.ArgumentType<Integer> intArg(int min, int max) {
        //#if MC >= 26.4
        //$$ return net.minecraft.commands.arguments.IntegerArgument.integer(min, max);
        //#else
        return com.mojang.brigadier.arguments.IntegerArgumentType.integer(min, max);
        //#endif
    }

    /** A float argument limited to the range. */
    private static com.mojang.brigadier.arguments.ArgumentType<Float> floatArg(float min, float max) {
        //#if MC >= 26.4
        //$$ return net.minecraft.commands.arguments.FloatArgument.floatArg(min, max);
        //#else
        return com.mojang.brigadier.arguments.FloatArgumentType.floatArg(min, max);
        //#endif
    }

    /** Thrown when a command given a fluid block receives a block with no flowing fluid. */
    private static SimpleCommandExceptionType notFluidException =new SimpleCommandExceptionType(new LiteralMessage("The block you provided is not a fluid block, or is not a fluid block that can flow."));


    /** Who may use the commands: owner level permission, or the owner of a singleplayer world even without cheats. */
    private static boolean canUseCommands(CommandSourceStack source) {
        return
                //#if MC>= 12111
                //$$ source.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_OWNER)
                //#else
                source.hasPermission(4)
                //#endif
                    || (source.getServer() != null && source.getServer().isSingleplayer() && source.getPlayer() != null && source.getServer().isSingleplayerOwner(
                //#if MC>= 12109
                source.getPlayer().nameAndId()
                //#else
                //$$ source.getPlayer().getGameProfile()
                //#endif
                ));
    }

    /**
     * Registers the {@code /flowing_fluids} command tree, called by each loader's command registration event.
     * <p>
     * The permission check differs from 26.4 on, where commands only accept checks the game can inspect: Fabric wraps
     * {@link #canUseCommands} in its own predicate, NeoForge can only require owner level permission.
     */
    public static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext commandBuildContext, @SuppressWarnings("unused") Commands.CommandSelection var3) {

        var commands = Commands.literal("flowing_fluids")
                .requires(
                        //#if MC >= 26.4 && FABRIC
                        //$$ // from 26.4 commands only take permission checks they can inspect, Fabric's wraps a custom one,
                        //$$ // denying anything that has no command source to check
                        //$$ net.fabricmc.fabric.api.permission.v1.PermissionPredicates.custom(context -> {
                        //$$     // a player's context holds the player's CommandSource under this key, not a stack
                        //$$     Object source = context.orElse(net.fabricmc.fabric.api.permission.v1.PermissionContext.COMMAND_SOURCE_STACK, null);
                        //$$     if (source instanceof CommandSourceStack stack) return canUseCommands(stack);
                        //$$     return context.orElse(net.fabricmc.fabric.api.permission.v1.PermissionContext.ENTITY, null) instanceof net.minecraft.server.level.ServerPlayer player
                        //$$             && canUseCommands(player.createCommandSourceStack());
                        //$$ }, false)
                        //#elseif MC >= 26.4 && NEOFORGE
                        //$$ //FIXME from 26.4 commands only take vanilla's serializable permission checks, and NeoForge has no
                        //$$ // custom hook, so the singleplayer-owner-without-cheats exception can't be expressed here
                        //$$ Commands.hasPermission(new net.minecraft.server.permissions.PermissionCheck.Require(net.minecraft.server.permissions.Permissions.COMMANDS_OWNER))
                        //#else
                        FFCommands::canUseCommands
                        //#endif
                ).then(Commands.literal("help")
                        .executes(c -> message(c, "Use any of the commands without adding any of it's arguments, E.G '/flowing_fluids settings', to get a description of what the command does and it's current value."))
                ).then(presets()
                ).then(Commands.literal("hide_start_message")
                        .executes(c -> {
                            FlowingFluids.config.hideStartMessage = true;
                            return messageAndSaveConfig(c, "The Flowing Fluids start message will no longer be shown to the first player joining.");
                        } )
                ).then(Commands.literal("advanced_settings")
                        .executes(commandContext -> message(commandContext, "Settings for Flowing Fluids, use these to change how fluids behave."))
                        .then(booleanCommand("plug_fluids_during_world_gen",
                                        "Enables or disables plugging all fluids that are generated with air beside or below them.\nThis is an IMMENSE reduction in lag during world generation.",
                                        "World gen fluid plugging is now enabled.",
                                        "World gen fluid plugging is now disabled.",
                                        a -> FlowingFluids.config.encloseAllFluidOnWorldGen = a, () -> FlowingFluids.config.encloseAllFluidOnWorldGen)
                        ).then(ignoreList(commandBuildContext)
                        ).then(Commands.literal("reset_all_to_defaults")
                                .executes(cont -> {
                                    FlowingFluids.config = new FFConfig();
                                    FFAutoPerformance.resetAuto();
                                    return messageAndSaveConfig(cont, "All Flowing Fluids settings have been reset to defaults.");
                                })
                        ).then(Commands.literal("appearance")
                                .executes(commandContext -> message(commandContext, "Appearance settings for Flowing Fluids, use these to change how fluids appear."))
                                .then(Commands.literal("flowing_texture")
                                        .executes(cont -> message(cont, "The flowing fluid texture is currently " + (FlowingFluids.config.hideFlowingTexture ? "hidden." : "shown.") + "\n This will make the fluids surface appear more still and less flickery while settling, this might conflict with mods affecting fluid rendering"))
                                        .then(Commands.literal("hidden")
                                                .executes(cont -> {
                                                    FlowingFluids.config.hideFlowingTexture = true;
                                                    return messageAndSaveConfig(cont, "Flowing fluid texture is now hidden.\nLiquids will no longer show the flowing texture on their surface.");
                                                })
                                        ).then(Commands.literal("shown")
                                                .executes(cont -> {
                                                    FlowingFluids.config.hideFlowingTexture = false;
                                                    return messageAndSaveConfig(cont, "Flowing fluid texture is now visible.\nLiquids will now show the flowing texture on their surface.");
                                                })
                                        )
                                ).then(booleanCommand("river_current_texture",
                                        "Controls if river biome water shows a flowing texture following the river downstream toward the ocean.\nThis is shown even when flowing_texture is hidden.\nRequires the river_currents setting to be on.",
                                        "River water will now visibly flow downstream.",
                                        "River water will no longer visibly flow.",
                                        a -> FlowingFluids.config.riverFlowVisuals = a, () -> FlowingFluids.config.riverFlowVisuals)
                                ).then(floatCommand("flowing_texture_speed",
                                        "Sets how fast flowing fluid textures animate compared to vanilla, e.g. 0.5 is half speed and 1 is vanilla speed.\nHow hard flowing fluids push entities is scaled by the same amount, so the push matches what you see.\nWith this mod flowing textures mostly show on river currents, which look calmer slowed down.\nThe default value is 0.5.",
                                        "speed", 0.05f, 1f,
                                        a -> FlowingFluids.config.flowingTextureSpeed = a, () -> FlowingFluids.config.flowingTextureSpeed)
                                )
                        ).then(booleanCommand("enable_mod",
                                "Enables or disables the mod, if disabled the mod will not affect any fluids.",
                                "FlowingFluids is now enabled, liquids will now have physics.",
                                "FlowingFluids is now disabled, vanilla liquid behaviour will be restored, Buckets will retain their partial fill amount until used.",
                                a -> FlowingFluids.config.enableMod = a,
                                () -> FlowingFluids.config.enableMod)

                        ).then(Commands.literal("sounds")
                                .then(enumCommand("displacement_sounds",
                                                "Controls whether or not fluid displacements, via pistons or otherwise, make sounds.",
                                                a -> FlowingFluids.config.displacementSounds = a, () -> FlowingFluids.config.displacementSounds,
                                                Pair.of(FFConfig.DisplacementSounds.NONE, "Displaced fluids will now be silent."),
                                                Pair.of(FFConfig.DisplacementSounds.BLOCKS_ONLY, "Displaced fluids will now only make sounds when displaced by placed blocks."),
                                                Pair.of(FFConfig.DisplacementSounds.PISTON_ONLY, "Displaced fluids will now only make sounds when displaced by pistons."),
                                                Pair.of(FFConfig.DisplacementSounds.BOTH, "Displaced fluids will now make sounds when displaced by both pistons and placed blocks.")
                                        )
                                ).then(floatChanceCommand("flow_sound_chance",
                                        "Controls how often flowing fluids make sounds when they flow. Default is 0.15 (15% chance per fluid flow). Set to 0 to disable flowing sounds.",
                                        (a) -> FlowingFluids.config.flowSoundChance = a,() -> FlowingFluids.config.flowSoundChance)
                                )
                        ).then(Commands.literal("behaviour")
                                .executes(commandContext -> message(commandContext, "Behaviour settings for Flowing Fluids, use these to change how fluids behave."))
                                .then(booleanCommand("river_currents",
                                        "Enables or disables river currents, the downstream flow of river biome water toward the ocean.\nThis is the master setting: when off the server does no river calculations and sends no river data.\nCreate water wheels can only be driven by rivers while this is on, and the river_current_texture and river_current_pushes settings also need it on.",
                                        "River currents are now enabled, every loaded chunk will be rechecked for rivers.",
                                        "River currents are now disabled, no river calculations or syncing will happen.",
                                        a -> FlowingFluids.config.riverFlowEnabled = a,
                                        () -> FlowingFluids.config.riverFlowEnabled)
                                ).then(intCommand("min_level_for_ice",
                                        "Controls the minimum level of water that will freeze, this is useful for making ice form in partial height water.\nThe default value is 4, and the maximum value is 8.",
                                        "level", 0, 8,
                                        a -> FlowingFluids.config.minWaterLevelForIce = a, () -> FlowingFluids.config.minWaterLevelForIce)
                                ).then(intCommand("fluid_processing_distance",
                                        "Allows you to set a block distance for fluid processing, works kinda like render distance but for fluid flowing.\n0 means infinite distance (works with chunk loaders far from players).\nThe default value is 0, and the maximum value is 256 (though it is limited by the servers processing chunk distance).\nPlease note this only affects the flowing calculation and refilling behaviours like rain.",
                                        "distance_in_blocks", 0, 256,
                                        a -> FlowingFluids.config.playerBlockDistanceForFlowing = a, () -> FlowingFluids.config.playerBlockDistanceForFlowing)
                                ).then(intCommand("min_level_for_obsidian",
                                        "Controls the minimum level of lava that will convert to obsidian, this is useful for making obsidian form more consistently.\nThe default value is 6, and the maximum value is 8.",
                                        "level", 0, 8,
                                        a -> FlowingFluids.config.minLavaLevelForObsidian = a, () -> FlowingFluids.config.minLavaLevelForObsidian)
                                ).then(seaLevelOverrides()
                                ).then(Commands.literal("random_tick_level_check_distance")
                                        .executes(cont -> message(cont, "Sets the distance fluids will check for other fluids to level with during random ticks, 0 means disabled, currently set to " + FlowingFluids.config.randomTickLevelingDistance))
                                        .then(Commands.argument("distance", intArg(0, 64))
                                                .executes(cont -> {
                                                    FlowingFluids.config.randomTickLevelingDistance = cont.getArgument("distance", Integer.class);
                                                    return messageAndSaveConfig(cont, "Random tick level check distance set to " + FlowingFluids.config.randomTickLevelingDistance);
                                                })
                                        )
                                ).then(Commands.literal("how_liquids_affect_entities")
                                        .then(booleanCommand("flow_pushes_boats",
                                                "Controls if boats are pushed by the flow angle that water visually has at the surface.\nTHIS MUST BE OFF FOR BOATS TO WORK PROPERLY IN PARTIAL HEIGHT FLUIDS!!!",
                                                "Boats will now be affected by water flow, THIS WILL BREAK BOATS!! they will not function correctly in partial height water",
                                                "Boats will no longer be affected by water flow. This will fix boats not working in partial height water.",
                                                (a) -> FlowingFluids.config.waterFlowAffectsBoats = a,() -> FlowingFluids.config.waterFlowAffectsBoats))
                                        .then(booleanCommand("flow_pushes_players",
                                                "Controls if players are pushed by the flow angle that water visually has at the surface.",
                                                (a) -> FlowingFluids.config.waterFlowAffectsPlayers = a,() -> FlowingFluids.config.waterFlowAffectsPlayers))
                                        .then(booleanCommand("flow_pushes_entities",
                                                "Controls if entities are pushed by the flow angle that water visually has at the surface.\nEXCEPT players, boats, and item entities, they have their own settings.",
                                                (a) -> FlowingFluids.config.waterFlowAffectsEntities = a,() -> FlowingFluids.config.waterFlowAffectsEntities))
                                        .then(booleanCommand("flow_pushes_items",
                                                "Controls if item entities are pushed by the flow angle that water visually has at the surface.",
                                                (a) -> FlowingFluids.config.waterFlowAffectsItems = a,() -> FlowingFluids.config.waterFlowAffectsItems))
                                        .then(booleanCommand("river_current_pushes",
                                                "Controls if the downstream current of river biome water pushes things.\nThe flow_pushes_<type> settings still decide which kinds of entity can be pushed at all.\nRequires the river_currents setting to be on.",
                                                "River currents will now push entities downstream.",
                                                "River currents will no longer push entities.",
                                                (a) -> FlowingFluids.config.riverFlowPushesEntities = a,() -> FlowingFluids.config.riverFlowPushesEntities))
                                        .then(floatCommand("river_current_item_drag",
                                                "Sets how much horizontal speed item entities lose each tick while in a river current, so they drift downstream instead of speeding away.\n0 disables this and items keep vanilla's very low water drag, reaching around 9 blocks a second.\nThe default value is 0.15, which settles items at around 1.6 blocks a second before flowing_texture_speed scaling.",
                                                "drag", 0f, 1f,
                                                (a) -> FlowingFluids.config.riverFlowItemDrag = a,() -> FlowingFluids.config.riverFlowItemDrag))
                                ).then(enumCommand("fluid_height",
                                        "Changes the heights fluids render/affect entities at, currently set to " + FlowingFluids.config.fullLiquidHeight + ".",
                                        a -> FlowingFluids.config.fullLiquidHeight = a, () -> FlowingFluids.config.fullLiquidHeight,
                                        Pair.of(FFConfig.LiquidHeight.REGULAR, "Fluids now render/affect entities up to regular height."),
                                        Pair.of(FFConfig.LiquidHeight.REGULAR_LOWER_BOUND, "Fluids now render/affect entities up to their regular height but will be almost flat at their lowest amount."),
                                        Pair.of(FFConfig.LiquidHeight.BLOCK_LOWER_BOUND, "Fluids now render/affect entities up to block height but will be almost flat at their lowest amount."),
                                        Pair.of(FFConfig.LiquidHeight.BLOCK, "Fluids now render/affect entities up to block height."),
                                        Pair.of(FFConfig.LiquidHeight.SLAB, "Fluids now render/affect entities up to half a block height."),
                                        Pair.of(FFConfig.LiquidHeight.CARPET, "All Fluids now render/affect entities with 1 pixel height."))
                                )
                                .then(Commands.literal("flow_distances")
                                        .executes(cont -> message(cont, "Modifies the distance fluids will search for slopes to flow down.\nThe vanilla value is always 4 for water but lava will vary between 2 and 4 depending on if it is in the Nether.\n§4WARNING: this setting is the biggest source of lag for all fluid flowing, this value is limited to 8 (as any higher will freeze your world) and I strongly suggest you never raise it above the default 4."))
                                        .then(Commands.literal("water")
                                                .executes(cont -> message(cont, "Modifies the distance water will search for slopes to flow down.\nThe vanilla value is always 4 for water.\nWater flow distance modifier is currently set to " + FlowingFluids.config.waterFlowDistance))
                                                .then(Commands.argument("distance", intArg(0, 8))
                                                        .executes(cont -> {
                                                            FlowingFluids.config.waterFlowDistance = cont.getArgument("distance", Integer.class);
                                                            return messageAndSaveConfig(cont, "Water flow distance set to " + FlowingFluids.config.waterFlowDistance);
                                                        })
                                                )
                                        ).then(Commands.literal("lava")
                                                .executes(cont -> message(cont, "Modifies the distance lava will search for slopes to flow down in the overworld.\nThe vanilla value is always 2 for lava in the overworld.\nLava flow distance modifier is currently set to " + FlowingFluids.config.lavaFlowDistance))
                                                .then(Commands.argument("distance", intArg(0, 8))
                                                        .executes(cont -> {
                                                            FlowingFluids.config.lavaFlowDistance = cont.getArgument("distance", Integer.class);
                                                            return messageAndSaveConfig(cont, "Lava flow distance set to " + FlowingFluids.config.lavaFlowDistance);
                                                        })
                                                )
                                        ).then(Commands.literal("lava_nether")
                                                .executes(cont -> message(cont, "Modifies the distance lava will search for slopes to flow down in the nether.\nThe vanilla value is always 4 for lava in the nether.\nLava flow distance modifier is currently set to " + FlowingFluids.config.lavaNetherFlowDistance))
                                                .then(Commands.argument("distance", intArg(0, 8))
                                                        .executes(cont -> {
                                                            FlowingFluids.config.lavaNetherFlowDistance = cont.getArgument("distance", Integer.class);
                                                            return messageAndSaveConfig(cont, "Nether lava flow distance set to " + FlowingFluids.config.lavaNetherFlowDistance);
                                                        })
                                                )
                                        )
                                ).then(Commands.literal("tick_delays__aka__flow_speeds")
                                        .executes(cont -> message(cont, "Modifies the tick delay fluids will have between spreading updates\nThe vanilla value is always 5 for water but lava will vary between 10 and 30 depending on if it is in the Nether."))
                                        .then(Commands.literal("water")
                                                .executes(cont -> message(cont, "Modifies the tick delay water will have between spreading updates.\nThe vanilla value is always 5 for water.\nWater tick delay modifier is currently set to " + FlowingFluids.config.waterTickDelay))
                                                .then(Commands.argument("delay", intArg(1, 255))
                                                        .executes(cont -> {
                                                            FlowingFluids.config.waterTickDelay = cont.getArgument("delay", Integer.class);
                                                            return messageAndSaveConfig(cont, "Water tick delay set to " + FlowingFluids.config.waterTickDelay);
                                                        })
                                                )
                                        ).then(Commands.literal("lava")
                                                .executes(cont -> message(cont, "Modifies the tick delay lava will have between spreading updates in the overworld.\nThe vanilla value is always 30 for lava in the overworld.\nLava tick delay modifier is currently set to " + FlowingFluids.config.lavaTickDelay))
                                                .then(Commands.argument("delay", intArg(1, 255))
                                                        .executes(cont -> {
                                                            FlowingFluids.config.lavaTickDelay = cont.getArgument("delay", Integer.class);
                                                            return messageAndSaveConfig(cont, "Lava tick delay set to " + FlowingFluids.config.lavaTickDelay);
                                                        })
                                                )
                                        ).then(Commands.literal("lava_nether")
                                                .executes(cont -> message(cont, "Modifies the tick delay lava will have between spreading updates in the nether.\nThe vanilla value is always 10 for lava in the nether.\nLava tick delay modifier is currently set to " + FlowingFluids.config.lavaNetherTickDelay))
                                                .then(Commands.argument("delay", intArg(1, 255))
                                                        .executes(cont -> {
                                                            FlowingFluids.config.lavaNetherTickDelay = cont.getArgument("delay", Integer.class);
                                                            return messageAndSaveConfig(cont, "Lava_nether tick delay set to " + FlowingFluids.config.lavaNetherTickDelay);
                                                        })
                                                )
                                        )
                                ).then(Commands.literal("pistons_and_displacement")
                                        .then(booleanCommand("pistons_push_fluids",
                                                "Enables or disables piston pushing, if disabled pistons will no longer push fluids but will cause fluid displacements like any placed block would.\nIf enabled pistons can push fluids the full regular piston distance and will be blocked by things like obsidian at the end.",
                                                "Piston pushing is now enabled.\nLiquids will now be pushed by pistons. You can modify the distance liquids are pushed by changing the displacement_distance_multiplier, but this does affect other things and may increase lag.",
                                                "Piston pushing is now disabled.\nLiquids will no longer be pushed by pistons.",
                                                a -> FlowingFluids.config.enablePistonPushing = a, () -> FlowingFluids.config.enablePistonPushing)
                                        ).then(booleanCommand("easy_piston_pumps",
                                                "Makes fluids above pistons delay their falling to make pumping upwards much easier.",
                                                a -> FlowingFluids.config.easyPistonPump = a, () -> FlowingFluids.config.easyPistonPump)
                                        ).then(booleanCommand("displace_fluids",
                                                "Enables or disables placed blocks displacing fluids, if disabled placed blocks will no longer displace fluids.",
                                                "Placed blocks displacing fluids is now enabled.\nLiquids will now be displaced by blocks placed inside them.",
                                                "Placed blocks displacing fluids is now disabled.\nLiquids will no longer be displaced by blocks placed inside them.",
                                                a -> FlowingFluids.config.enableDisplacement = a, () -> FlowingFluids.config.enableDisplacement)
                                        ).then(floatCommand("displacement_distance_multiplier",
                                                        "Sets a multiplier for how far fluids will try to be displaced when a block is placed inside them, or a piston pushes them, higher values mean further displacement.\nThe default value is 1.0, min is 0.1, and a maximum of 3.0.",
                                                        "multiplier", 0.1f, 3.0f,
                                                        a -> FlowingFluids.config.displacementDepthMultiplier = a, () -> FlowingFluids.config.displacementDepthMultiplier
                                                )
                                        )
                                ).then(Commands.literal("waterlogged_blocks_flow_mode")
                                        .executes(cont -> message(cont, "Controls how water flows into or out of water loggable blocks. " +
                                                "Water loggable blocks can hold any water level and level out with nearby water like regular water blocks. " +
                                                "Modded water loggable blocks that can only be full or empty treat 'in_and_out' as 'in_from_top_out_sides_or_down', as two side by side would flicker endlessly." +
                                                " Sea grass and kelp are excluded from this setting and will always break in waters absence, current setting: " + FlowingFluids.config.waterLogFlowModeV2))
                                        .then(Commands.literal("in_and_out")
                                                .executes(cont -> {
                                                    FlowingFluids.config.waterLogFlowModeV2 = FFConfig.WaterLogFlowMode.IN_AND_OUT;
                                                    return messageAndSaveConfig(cont, "Water will flow into and out of water loggable blocks in any direction, the same as regular water blocks.");
                                                })
                                        ).then(Commands.literal("only_in")
                                                .executes(cont -> {
                                                    FlowingFluids.config.waterLogFlowModeV2 = FFConfig.WaterLogFlowMode.ONLY_IN;
                                                    return messageAndSaveConfig(cont, "Water will only flow into water loggable blocks, and never out of them.");
                                                })
                                        ).then(Commands.literal("only_out")
                                                .executes(cont -> {
                                                    FlowingFluids.config.waterLogFlowModeV2 = FFConfig.WaterLogFlowMode.ONLY_OUT;
                                                    return messageAndSaveConfig(cont, "Water will only flow out of water loggable blocks, and never into them.");
                                                })
                                        ).then(Commands.literal("in_from_top_out_sides_or_down")
                                                .executes(cont -> {
                                                    FlowingFluids.config.waterLogFlowModeV2 = FFConfig.WaterLogFlowMode.IN_FROM_TOP_ELSE_OUT;
                                                    return messageAndSaveConfig(cont, "Water will flow into water loggable blocks only from the top, and out of them from the sides or bottom.");
                                                })
                                        ).then(Commands.literal("in_from_sides_or_top_out_down")
                                                .executes(cont -> {
                                                    FlowingFluids.config.waterLogFlowModeV2 = FFConfig.WaterLogFlowMode.OUT_DOWN_ELSE_IN;
                                                    return messageAndSaveConfig(cont, "Water will flow into water loggable blocks from the sides or top, and out of them from the bottom, if possible.");
                                                })
                                        ).then(Commands.literal("ignore")
                                                .executes(cont -> {
                                                    FlowingFluids.config.waterLogFlowModeV2 = FFConfig.WaterLogFlowMode.IGNORE;
                                                    return messageAndSaveConfig(cont, "Water flowing will ignore water loggable blocks entirely.");
                                                })
                                        )
                                ).then(booleanCommand("flow_over_edges",
                                        "Controls if liquids flow over nearby edges, or will stay at the ledge.",
                                        "Liquids at their minimum height will now flow to and over nearby edges, up to 4 blocks away.",
                                        "Liquids at their minimum height will no longer flow to and over nearby edges.",
                                        a -> FlowingFluids.config.flowToEdges = a, () -> FlowingFluids.config.flowToEdges)
                                )
                        ).then(drainAndFill()
                        )
                ).then(debug(commandBuildContext)
                );

        if (FlowingFluids.isThisModLoaded("create")) {
            commands.then(create());
        }
        if (FlowingFluids.isThisModLoaded("tfc")) {
            commands.then(terraFirmaCraft());
        }

        dispatcher.register(commands);
    }

    /**
     * Removes the fluid in up to 10000 connected blocks within 32 blocks of the position, like a sponge with no limits:
     * waterloggable blocks are drained, fluid blocks become air, and kelp and sea grass are broken, dropping their items.
     *
     * @return the number of blocks drained, plus one for the start position, which is always counted
     */
    private static int superSponge(Level level, BlockPos pos, Fluid fluid) {

        final var yes =
                //#if MC>=12104
                BlockPos.TraversalNodeStatus.ACCEPT;
                //#else
                //$$ true;
                //#endif
        final var no =
                //#if MC>=12104
                BlockPos.TraversalNodeStatus.SKIP;
                //#else
                //$$ false;
                //#endif

        return BlockPos.breadthFirstTraversal(pos, 32, 10000, (blockPos, consumer) -> {
            for (Direction direction : Direction.values()) {
                consumer.accept(blockPos.relative(direction));
            }
        }, (blockPos2) -> {
            if (blockPos2.equals(pos)) {
                return yes;
            } else {
                BlockState blockState = level.getBlockState(blockPos2);
                FluidState fluidState = blockState.getFluidState();
                if (!FFFluidUtils.isSame(fluidState.getType(), fluid)) {
                    return no;
                } else {
                    Block block = blockState.getBlock();
                    if (block instanceof final BucketPickup bucketPickup) {
                        if (!bucketPickup.pickupBlock(
                                //#if MC >= 12100
                                null,
                                //#endif
                                level, blockPos2, blockState).isEmpty()) {
                            return yes;
                        }
                    }

                    if (blockState.getBlock() instanceof LiquidBlock) {
                        level.setBlock(blockPos2, Blocks.AIR.defaultBlockState(), 3);
                    } else {
                        if (!blockState.is(Blocks.KELP) && !blockState.is(Blocks.KELP_PLANT) && !blockState.is(Blocks.SEAGRASS) && !blockState.is(Blocks.TALL_SEAGRASS)) {
                            return no;
                        }

                        BlockEntity blockEntity = blockState.hasBlockEntity() ? level.getBlockEntity(blockPos2) : null;
                        Block.dropResources(blockState, level, blockPos2, blockEntity);
                        level.setBlock(blockPos2, Blocks.AIR.defaultBlockState(), 3);
                    }

                    return yes;
                }
            }
        });
    }
}
