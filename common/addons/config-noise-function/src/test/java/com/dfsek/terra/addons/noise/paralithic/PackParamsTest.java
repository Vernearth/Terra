package com.dfsek.terra.addons.noise.paralithic;

import com.dfsek.paralithic.eval.parser.Parser.ParseOptions;
import com.dfsek.terra.api.config.PackParams;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;


class PackParamsTest {
    private static final String TEXT = "param height = 40 in 10..80; param wide = 9; height + x / wide - y";

    private static ExpressionEnvironment load() {
        return new ExpressionEnvironment(new ParseOptions(), null, new WorldValues());
    }

    private static double at(ExpressionEnvironment environment) throws Exception {
        return environment.compile(TEXT, Map.of(), Map.of(), "x", "y", "z").evaluate(null, 18, 5, 0);
    }

    @AfterEach
    void clean() {
        PackParams.reset("");
    }

    @Test
    void anotherValueIsUsedByTheNextLoad() throws Exception {
        ExpressionEnvironment before = load();
        assertEquals(37, at(before));
        PackParams.change("", "height", 55);
        // What is loaded stays as it is.
        assertEquals(37, at(before));
        ExpressionEnvironment after = load();
        assertEquals(52, at(after));
        PackParams.Value height = after.params().all().get().getFirst();
        assertEquals(new PackParams.Value("height", 40, 10, 80, 55), height);
        PackParams.change("other", "wide", 1);
        assertEquals(52, at(load()));
        PackParams.reset("");
        assertEquals(37, at(load()));
    }
}
