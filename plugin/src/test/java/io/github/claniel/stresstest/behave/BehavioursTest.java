package io.github.claniel.stresstest.behave;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.claniel.stresstest.Profile;
import io.github.claniel.stresstest.config.Settings;
import java.util.EnumMap;
import java.util.Map;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

class BehavioursTest {

    @Test
    void everyProfileHasABehaviour() {
        for (Profile p : Profile.values()) {
            if (p == Profile.MIXED) {
                assertThrows(IllegalArgumentException.class, () -> Behaviours.create(p));
            } else {
                assertNotNull(Behaviours.create(p));
            }
        }
    }

    @Test
    void mixFollowsTheWeights() {
        Map<Profile, Integer> weights = Settings.defaultWeights();
        Map<Profile, Integer> counts = new EnumMap<>(Profile.class);
        SplittableRandom random = new SplittableRandom(42);
        int n = 20000;
        for (int i = 0; i < n; i++) {
            counts.merge(Behaviours.pick(weights, random), 1, Integer::sum);
        }
        int total = weights.values().stream().mapToInt(Integer::intValue).sum();
        for (var e : weights.entrySet()) {
            double expected = (double) e.getValue() / total;
            double got = counts.getOrDefault(e.getKey(), 0) / (double) n;
            assertEquals(expected, got, 0.02, e.getKey().id());
        }
        assertTrue(!counts.containsKey(Profile.MIXED));
    }

    @Test
    void zeroWeightIsNeverPicked() {
        Map<Profile, Integer> weights = new EnumMap<>(Profile.class);
        weights.put(Profile.IDLE, 0);
        weights.put(Profile.FIGHT, 1);
        SplittableRandom random = new SplittableRandom(1);
        for (int i = 0; i < 1000; i++) {
            assertEquals(Profile.FIGHT, Behaviours.pick(weights, random));
        }
    }
}
