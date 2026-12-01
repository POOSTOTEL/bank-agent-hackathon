package by.bankagent.mock.support;

import by.bankagent.mock.common.BankMockProperties;
import by.bankagent.mock.seed.SeedData;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import tools.jackson.databind.json.JsonMapper;

/** Seed data for tests that build components without the Spring context. */
public final class Seeds {

    /** The data set of the hackathon organizers, kept with all its discrepancies: mock behaviour is tested on it. */
    public static final String ORGANIZERS_LOCATION = "classpath:seed-organizers/";

    private static final String GENERATED_LOCATION = "classpath:seed/";

    private Seeds() {
    }

    public static SeedData organizers() {
        return at(ORGANIZERS_LOCATION);
    }

    /** The data set the mock ships with, written by tools/seed-generator. */
    public static SeedData generated() {
        return at(GENERATED_LOCATION);
    }

    public static SeedData at(String location) {
        return new SeedData(new PathMatchingResourcePatternResolver(), JsonMapper.builder().build(),
                new BankMockProperties(null, null, null, null, new BankMockProperties.Seed(location)));
    }
}
