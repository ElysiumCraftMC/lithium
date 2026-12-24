package me.jellysquid.mods.lithium.common.world.interests.iterator;

import me.jellysquid.mods.lithium.common.util.Distances;
import me.jellysquid.mods.lithium.common.util.Pos;
import me.jellysquid.mods.lithium.common.util.tuples.SortedPointOfInterest;
import me.jellysquid.mods.lithium.common.world.interests.PointOfInterestSetExtended;
import me.jellysquid.mods.lithium.common.world.interests.RegionBasedStorageSectionExtended;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.util.registry.RegistryEntry;
import net.minecraft.world.poi.PointOfInterest;
import net.minecraft.world.poi.PointOfInterestSet;
import net.minecraft.world.poi.PointOfInterestStorage;
import net.minecraft.world.poi.PointOfInterestType;
import org.jetbrains.annotations.Nullable;

import java.util.BitSet;
import java.util.Comparator;
import java.util.Optional;
import java.util.PriorityQueue;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * A specialized spliterator which returns points of interests from the center of the search radius, outwards. This can
 * provide a huge reduction in time for situations where an entity needs to search for a point of interest around a
 * location in the world. For example, nether portals ordinarily search a huge volume around the "expected" location
 * of a portal, but it is almost always right at or nearby to the search origin.
 * <p>
 * The chunks are visited in square rings around the origin. The sections of the visited chunks and the points of the
 * visited sections are kept in priority queues. Points are only returned when no unvisited section or ring can contain
 * a point that comes first. Rings and sections that are too far away are not visited at all if a closer point is accepted.
 */
public class NearbyPointOfInterestStream extends Spliterators.AbstractSpliterator<PointOfInterest> {
    private static final Comparator<SortedPointOfInterest> CHUNK_SECTION_ORDER = Comparator
            .<SortedPointOfInterest>comparingInt(point -> ChunkSectionPos.getSectionCoord(point.getZ()))
            .thenComparingInt(point -> ChunkSectionPos.getSectionCoord(point.getX()))
            .thenComparingInt(point -> ChunkSectionPos.getSectionCoord(point.getY()))
            .thenComparingInt(SortedPointOfInterest::collectionOrder);
    /**
     * Order of the points: Closest point first. If several exist, the order in which vanilla collects the points, which
     * is most negative chunk Z, then most negative chunk X, then most negative section Y, then the chunk section's order.
     */
    private static final Comparator<SortedPointOfInterest> POINT_ORDER = Comparator
            .comparingDouble(SortedPointOfInterest::distanceSq)
            .thenComparing(CHUNK_SECTION_ORDER);
    /**
     * Like above, but the point with the most negative Y is preferred over all other points with the same distance.
     */
    private static final Comparator<SortedPointOfInterest> NEGATIVE_Y_POINT_ORDER = Comparator
            .comparingDouble(SortedPointOfInterest::distanceSq)
            .thenComparingInt(SortedPointOfInterest::getY)
            .thenComparing(CHUNK_SECTION_ORDER);

    private final RegionBasedStorageSectionExtended<PointOfInterestSet> storage;

    private final Predicate<RegistryEntry<PointOfInterestType>> typeSelector;
    private final PointOfInterestStorage.OccupationStatus occupationStatus;
    private final Predicate<PointOfInterest> afterSortingPredicate;
    private final Consumer<PointOfInterest> collector;

    private final BlockPos origin;
    private final int radius;
    private final boolean useSquareDistanceLimit;

    private final PriorityQueue<SortedPointOfInterest> points;
    private final PriorityQueue<QueuedSection> sections;
    private int collectedPoints;

    private final int maxRing;
    private int nextRing;
    private double nextRingMinDistanceSq;

    public NearbyPointOfInterestStream(Predicate<RegistryEntry<PointOfInterestType>> typeSelector,
                                       PointOfInterestStorage.OccupationStatus status,
                                       boolean useSquareDistanceLimit,
                                       boolean preferNegativeY,
                                       @Nullable Predicate<PointOfInterest> afterSortingPredicate,
                                       BlockPos origin, int radius,
                                       RegionBasedStorageSectionExtended<PointOfInterestSet> storage) {
        super(Long.MAX_VALUE, Spliterator.ORDERED);

        this.storage = storage;
        this.occupationStatus = status;
        this.typeSelector = typeSelector;
        this.afterSortingPredicate = afterSortingPredicate;
        this.origin = origin;
        this.radius = radius;
        this.useSquareDistanceLimit = useSquareDistanceLimit;

        this.points = new PriorityQueue<>(preferNegativeY ? NEGATIVE_Y_POINT_ORDER : POINT_ORDER);
        this.sections = new PriorityQueue<>(Comparator.comparingDouble(QueuedSection::minDistanceSq));
        double radiusSq = radius * radius;
        this.collector = point -> {
            BlockPos pos = point.getPos();
            if (useSquareDistanceLimit ? Distances.isWithinSquareRadius(origin, radius, pos) : Distances.isWithinCircleRadius(origin, radiusSq, pos)) {
                this.points.add(new SortedPointOfInterest(point, origin, this.collectedPoints++));
            }
        };

        int originChunkX = Pos.ChunkCoord.fromBlockCoord(origin.getX());
        int originChunkZ = Pos.ChunkCoord.fromBlockCoord(origin.getZ());
        this.maxRing = radius < 0 ? -1 : Math.max(
                Math.max(Pos.ChunkCoord.fromBlockCoord(origin.getX() + radius) - originChunkX, originChunkX - Pos.ChunkCoord.fromBlockCoord(origin.getX() - radius)),
                Math.max(Pos.ChunkCoord.fromBlockCoord(origin.getZ() + radius) - originChunkZ, originChunkZ - Pos.ChunkCoord.fromBlockCoord(origin.getZ() - radius))
        );
        this.nextRing = 0;
        this.nextRingMinDistanceSq = this.maxRing < 0 ? Double.POSITIVE_INFINITY : 0;
    }

    @Override
    public boolean tryAdvance(Consumer<? super PointOfInterest> action) {
        while (true) {
            SortedPointOfInterest nextPoint = this.points.peek();
            QueuedSection nextSection = this.sections.peek();
            double nextSectionDistanceSq = nextSection == null ? Double.POSITIVE_INFINITY : nextSection.minDistanceSq();

            // Points with the same distance as an unvisited section or ring must wait, because their order is not known yet
            if (nextPoint != null && nextPoint.distanceSq() < nextSectionDistanceSq && nextPoint.distanceSq() < this.nextRingMinDistanceSq) {
                this.points.poll();
                if (this.afterSortingPredicate == null || this.afterSortingPredicate.test(nextPoint.poi())) {
                    action.accept(nextPoint.poi());
                    return true;
                }
            } else if (nextSection != null && nextSectionDistanceSq <= this.nextRingMinDistanceSq) {
                this.sections.poll();
                nextSection.set().collectMatchingPoints(this.typeSelector, this.occupationStatus, this.collector);
            } else if (this.nextRing <= this.maxRing) {
                this.queueSectionsOfNextRing();
            } else {
                return false;
            }
        }
    }

    private void queueSectionsOfNextRing() {
        int ring = this.nextRing++;
        int originChunkX = Pos.ChunkCoord.fromBlockCoord(this.origin.getX());
        int originChunkZ = Pos.ChunkCoord.fromBlockCoord(this.origin.getZ());

        for (int offsetZ = -ring; offsetZ <= ring; offsetZ++) {
            boolean isEdge = offsetZ == -ring || offsetZ == ring;
            int stepX = isEdge ? 1 : 2 * ring;
            for (int offsetX = -ring; offsetX <= ring; offsetX += stepX) {
                this.queueSectionsOfChunk(originChunkX + offsetX, originChunkZ + offsetZ);
            }
        }

        if (this.nextRing > this.maxRing) {
            this.nextRingMinDistanceSq = Double.POSITIVE_INFINITY;
        } else {
            int distanceToNegativeEdge = Math.min(this.origin.getX() & 15, this.origin.getZ() & 15) + 1;
            int distanceToPositiveEdge = 16 - Math.max(this.origin.getX() & 15, this.origin.getZ() & 15);
            double minDistance = Math.min(distanceToNegativeEdge, distanceToPositiveEdge) + 16 * (this.nextRing - 1);
            this.nextRingMinDistanceSq = minDistance * minDistance;
        }
    }

    private void queueSectionsOfChunk(int chunkX, int chunkZ) {
        double distanceX = Distances.getDistanceToSection(this.origin.getX(), chunkX);
        double distanceZ = Distances.getDistanceToSection(this.origin.getZ(), chunkZ);
        double horizontalDistanceSq = distanceX * distanceX + distanceZ * distanceZ;
        double radiusSq = this.radius * this.radius;
        if (this.useSquareDistanceLimit ? Math.max(distanceX, distanceZ) > this.radius : horizontalDistanceSq > radiusSq) {
            return;
        }

        BitSet sectionsWithPoints = this.storage.getNonEmptyPOISections(chunkX, chunkZ);
        for (int yIndex = sectionsWithPoints.nextSetBit(0); yIndex >= 0; yIndex = sectionsWithPoints.nextSetBit(yIndex + 1)) {
            int sectionY = this.storage.getSectionYFromIndex(yIndex);
            double distanceY = Distances.getDistanceToSection(this.origin.getY(), sectionY);
            double distanceSq = horizontalDistanceSq + distanceY * distanceY;
            if (this.useSquareDistanceLimit || distanceSq <= radiusSq) {
                Optional<PointOfInterestSet> set = this.storage.getLoadedElement(ChunkSectionPos.asLong(chunkX, sectionY, chunkZ));
                if (set.isPresent() && ((PointOfInterestSetExtended) set.get()).hasMatchingType(this.typeSelector)) {
                    this.sections.add(new QueuedSection((PointOfInterestSetExtended) set.get(), distanceSq));
                }
            }
        }
    }

    private record QueuedSection(PointOfInterestSetExtended set, double minDistanceSq) {
    }
}
