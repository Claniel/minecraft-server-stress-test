package io.github.claniel.stresstest.behave;

import io.github.claniel.stresstest.Profile;
import java.util.Map;
import java.util.SplittableRandom;

/** Creates the behaviour for a profile. */
public final class Behaviours {

    private Behaviours() {
    }

    public static Behaviour create(Profile profile) {
        return switch (profile) {
            case IDLE -> new Idle();
            case EXPLORE -> new Explore();
            case ELYTRA -> new Elytra();
            case BUILD -> new Build();
            case FIGHT -> new Fight();
            case FARM -> new Farm();
            case CHAT -> new Chat();
            case MIXED -> throw new IllegalArgumentException("pick a profile for each bot first");
        };
    }

    /** For the mixed profile: a profile for one bot, by weight. */
    public static Profile pick(Map<Profile, Integer> weights, SplittableRandom random) {
        int total = 0;
        for (int w : weights.values()) {
            total += w;
        }
        int roll = random.nextInt(Math.max(1, total));
        for (Profile p : Profile.values()) {
            Integer w = weights.get(p);
            if (w == null || w <= 0) {
                continue;
            }
            if (roll < w) {
                return p;
            }
            roll -= w;
        }
        return Profile.IDLE;
    }
}
