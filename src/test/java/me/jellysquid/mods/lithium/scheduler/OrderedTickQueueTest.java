package me.jellysquid.mods.lithium.scheduler;

import me.jellysquid.mods.lithium.common.world.scheduler.OrderedTickQueue;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.TickPriority;
import net.minecraft.world.tick.OrderedTick;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;
import java.util.Random;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

public class OrderedTickQueueTest {
    private static OrderedTick<String> tick(long subTickOrder) {
        return new OrderedTick<>("type", BlockPos.ORIGIN, 0, TickPriority.NORMAL, subTickOrder);
    }

    @Test
    public void behavesLikePriorityQueue() {
        Random random = new Random(1);
        for (int run = 0; run < 2000; run++) {
            OrderedTickQueue<String> queue = new OrderedTickQueue<>();
            PriorityQueue<OrderedTick<String>> expected = new PriorityQueue<>(Comparator.comparingLong(OrderedTick::subTickOrder));
            long order = 1000;
            for (int op = 0; op < 300; op++) {
                switch (random.nextInt(run % 2 == 0 ? 5 : 12)) {
                    case 0, 1 -> assertSame(expected.poll(), queue.poll());
                    case 2 -> {
                        if (random.nextInt(4) == 0) {
                            int modulo = 1 + random.nextInt(4);
                            Predicate<OrderedTick<String>> predicate = t -> t.subTickOrder() % modulo == 0;
                            assertEquals(expected.removeIf(predicate), queue.removeIf(predicate));
                        }
                    }
                    case 3 -> {
                        if (random.nextInt(4) == 0) {
                            List<OrderedTick<String>> sorted = new ArrayList<>(expected);
                            sorted.sort(expected.comparator());
                            assertEquals(sorted, new ArrayList<>(queue));
                        }
                    }
                    default -> {
                        order++;
                        //All sub tick orders are unique. The negative ones are in descending order, i.e. unsorted.
                        OrderedTick<String> tick = tick(random.nextInt(8) == 0 ? -order : order);
                        queue.offer(tick);
                        expected.offer(tick);
                    }
                }
                queue.checkConsistency();
                assertSame(expected.peek(), queue.peek());
                assertEquals(expected.size(), queue.size());
                assertEquals(expected.isEmpty(), queue.isEmpty());
            }
        }
    }

    @Test
    public void removeIfAfterPollDoesNotVisitConsumedElements() {
        OrderedTickQueue<String> queue = new OrderedTickQueue<>();
        for (int i = 0; i < 10; i++) {
            queue.offer(tick(i));
        }
        assertEquals(0, queue.poll().subTickOrder());
        assertTrue(queue.removeIf(t -> t.subTickOrder() == 9));
        assertEquals(8, queue.size());
        queue.checkConsistency();
    }
}
