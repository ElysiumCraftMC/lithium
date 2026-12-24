package me.jellysquid.mods.lithium.mixin.gen.cached_generator_settings;

import net.minecraft.util.registry.RegistryEntry;
import net.minecraft.world.gen.chunk.ChunkGeneratorSettings;
import net.minecraft.world.gen.chunk.NoiseChunkGenerator;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(NoiseChunkGenerator.class)
public class NoiseChunkGeneratorMixin {

    @Shadow
    @Final
    protected RegistryEntry<ChunkGeneratorSettings> settings;
    @Unique
    private int cachedSeaLevel = Integer.MIN_VALUE;

    /**
     * Use cached sea level instead of retrieving from the registry every time.
     * This method is called for every block in the chunk so this will save a lot of registry lookups.
     *
     * @author SuperCoder79, 2No2Name
     * @reason avoid registry lookup
     */
    @Overwrite
    public int getSeaLevel() {
        //Lazy initialization, because the registry entry might not be bound yet in the constructor
        if (this.cachedSeaLevel == Integer.MIN_VALUE) {
            this.cachedSeaLevel = this.settings.value().seaLevel();
        }
        return this.cachedSeaLevel;
    }
}
