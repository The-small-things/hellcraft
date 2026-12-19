package net.thesmallthings.hellcraft.world;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.NoiseBiomeResolver;
import net.thesmallthings.hellcraft.HellcraftMod;

import java.util.EnumMap;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Biome source {@code hellcraft:circles}: picks the biome of whichever ring of Hell a position falls in. It also carries the
 * world's {@link WorldOptions} (its {@code options} field), so they are saved with the world in level.dat.
 */
public class InfernoBiomeSource extends BiomeSource {
	public static final MapCodec<InfernoBiomeSource> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
			RegistryOps.retrieveGetter(Registries.BIOME),
			WorldOptions.FIELD.forGetter(InfernoBiomeSource::options)
	).apply(instance, InfernoBiomeSource::new));

	private final Map<Zone, Holder<Biome>> biomes = new EnumMap<>(Zone.class);
	/** The Noble Castle's green meadow, inside Limbo. */
	private final Holder<Biome> castle;

	private final WorldOptions options;

	public InfernoBiomeSource(HolderGetter<Biome> getter, WorldOptions options) {
		this.options = options;
		for (Zone zone : Zone.values()) {
			biomes.put(zone, getter.getOrThrow(ResourceKey.create(Registries.BIOME, HellcraftMod.id(zone.id()))));
		}
		castle = getter.getOrThrow(ResourceKey.create(Registries.BIOME, HellcraftMod.id("noble_castle")));
	}

	/** How this world was asked to be made (see {@link WorldOptions}). */
	public WorldOptions options() {
		return options;
	}

	@Override
	protected MapCodec<? extends BiomeSource> codec() {
		return CODEC;
	}

	@Override
	protected Stream<Holder<Biome>> collectPossibleBiomes() {
		return Stream.concat(biomes.values().stream(), Stream.of(castle));
	}

	@Override
	public NoiseBiomeResolver createResolver(Climate.Sampler sampler) {
		return (quartX, quartY, quartZ) -> {
			int x = (quartX << 2) + 2;
			int z = (quartZ << 2) + 2;
			return NobleCastle.green(x, z) ? castle : biomes.get(InfernoGeometry.zoneAt(x, z));
		};
	}
}
