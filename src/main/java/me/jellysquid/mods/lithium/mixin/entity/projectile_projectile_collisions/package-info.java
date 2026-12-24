@MixinConfigOption(
        description = "Projectiles only search for entities that can be hit by projectiles. This avoids lag with many projectiles close to each other, as most projectiles cannot hit each other.",
        depends = @MixinConfigDependency(dependencyPath = "mixin.chunk.entity_class_groups")
)
package me.jellysquid.mods.lithium.mixin.entity.projectile_projectile_collisions;

import net.caffeinemc.gradle.MixinConfigDependency;
import net.caffeinemc.gradle.MixinConfigOption;
