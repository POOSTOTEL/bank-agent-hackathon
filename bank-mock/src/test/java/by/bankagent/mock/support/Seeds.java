package by.bankagent.mock.support;

import by.bankagent.mock.seed.SeedData;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import tools.jackson.databind.json.JsonMapper;

/** Seed data for tests that build components without the Spring context. */
public final class Seeds {

    private Seeds() {
    }

    public static SeedData load() {
        return new SeedData(new PathMatchingResourcePatternResolver(), JsonMapper.builder().build());
    }
}
