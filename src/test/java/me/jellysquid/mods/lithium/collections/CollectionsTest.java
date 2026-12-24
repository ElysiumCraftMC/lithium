package me.jellysquid.mods.lithium.collections;

import me.jellysquid.mods.lithium.common.util.collections.*;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

public class CollectionsTest {

    @Test
    public void maskedListGetIncludesFirstElement() {
        MaskedList<String> masked = new MaskedList<>();
        ReferenceMaskedList<String> referenceMasked = new ReferenceMaskedList<>();
        for (List<String> list : List.of(masked, referenceMasked)) {
            list.addAll(List.of("a", "b", "c"));
            assertEquals("a", list.get(0));
            assertEquals("c", list.get(2));
        }
        masked.setVisible("a", false);
        referenceMasked.setVisible("a", false);
        for (List<String> list : List.of(masked, referenceMasked)) {
            assertEquals("b", list.get(0));
            assertEquals(List.of("b", "c"), list);
        }
    }

    @Test
    public void maskedListsSurviveManyRemovals() {
        Random random = new Random(3);
        for (int run = 0; run < 500; run++) {
            MaskedList<Integer> masked = new MaskedList<>();
            ReferenceMaskedList<Integer> referenceMasked = new ReferenceMaskedList<>();
            List<Integer> expected = new ArrayList<>();
            Integer[] elements = new Integer[40];
            Arrays.setAll(elements, i -> i + 100000);
            for (int op = 0; op < 200; op++) {
                Integer element = elements[random.nextInt(elements.length)];
                if (expected.contains(element)) {
                    expected.remove(element);
                    assertTrue(masked.remove(element));
                    assertTrue(referenceMasked.remove(element));
                } else {
                    expected.add(element);
                    masked.add(element);
                    referenceMasked.add(element);
                }
                assertEquals(expected, masked);
                assertEquals(expected, referenceMasked);
            }
        }
    }

    @Test
    public void rejectedDuplicateKeepsMaskedListIntact() {
        MaskedList<String> masked = new MaskedList<>();
        masked.addAll(List.of("a", "b"));
        assertThrows(IllegalStateException.class, () -> masked.add("a"));
        masked.setVisible("a", false);
        assertEquals(List.of("b"), masked);
        assertThrows(NoSuchElementException.class, () -> new MaskedList<String>().iterator().next());
    }

    @Test
    public void bucketedListHandlesEmptyBuckets() {
        BucketedList<String> list = new BucketedList<>(20000);
        list.addToBucket(19999, "last");
        list.addToBucket(3, "first");
        assertEquals(List.of("first", "last"), list);
        Iterator<String> iterator = list.iterator();
        iterator.next();
        iterator.next();
        assertThrows(NoSuchElementException.class, iterator::next);
    }

    @Test
    public void listeningMapReportsReplacedValue() {
        List<String> events = new ArrayList<>();
        ListeningLong2ObjectOpenHashMap<String> map = new ListeningLong2ObjectOpenHashMap<>((k, v) -> events.add("+" + v), (k, v) -> events.add("-" + v));
        map.put(1, "old");
        map.put(1, "new");
        map.remove(1);
        assertEquals(List.of("+old", "-old", "+new", "-new"), events);
    }

    @Test
    public void hashedReferenceListStaysInSync() {
        Object[] elements = new Object[12];
        Arrays.setAll(elements, i -> "e" + i);
        Random random = new Random(5);
        for (int run = 0; run < 1000; run++) {
            List<Object> expected = new ArrayList<>(List.of(elements[0], elements[1], elements[1]));
            HashedReferenceList<Object> list = new HashedReferenceList<>(expected);
            for (int op = 0; op < 100; op++) {
                Object element = elements[random.nextInt(elements.length)];
                List<Object> several = List.of(element, elements[random.nextInt(elements.length)]);
                int index = random.nextInt(expected.size() + 1);
                switch (random.nextInt(9)) {
                    case 0, 1 -> assertEquals(expected.add(element), list.add(element));
                    case 2 -> assertEquals(expected.remove(element), list.remove(element));
                    case 3 -> assertEquals(expected.addAll(index, several), list.addAll(index, several));
                    case 4 -> assertEquals(expected.removeAll(several), list.removeAll(several));
                    case 5 -> {
                        if (random.nextInt(4) == 0) {
                            assertEquals(expected.retainAll(several), list.retainAll(several));
                        }
                    }
                    case 6 -> {
                        if (index < expected.size()) {
                            assertEquals(expected.set(index, element), list.set(index, element));
                        }
                    }
                    case 7 -> {
                        ListIterator<Object> a = expected.listIterator(), b = list.listIterator();
                        while (a.hasNext()) {
                            assertSame(a.next(), b.next());
                            int action = random.nextInt(6);
                            if (action == 0) {
                                a.remove();
                                b.remove();
                            } else if (action == 1) {
                                a.set(element);
                                b.set(element);
                            }
                        }
                    }
                    default -> {
                        expected.add(index, element);
                        list.add(index, element);
                    }
                }
                assertArrayEquals(expected.toArray(), list.toArray());
                for (Object o : elements) {
                    assertEquals(expected.contains(o), list.contains(o));
                }
            }
        }
    }
}
