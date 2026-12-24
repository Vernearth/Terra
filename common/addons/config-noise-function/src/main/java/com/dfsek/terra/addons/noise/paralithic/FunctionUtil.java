package com.dfsek.terra.addons.noise.paralithic;

import com.dfsek.paralithic.eval.tokenizer.ParseException;
import com.dfsek.paralithic.functions.Function;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import java.util.Map;

import com.dfsek.terra.addons.noise.config.DimensionApplicableNoiseSampler;
import com.dfsek.terra.addons.noise.config.templates.FunctionTemplate;
import com.dfsek.terra.addons.noise.paralithic.noise.SaltedNoiseFunction2;
import com.dfsek.terra.addons.noise.paralithic.noise.SaltedNoiseFunction3;


public class FunctionUtil {
    private FunctionUtil() { }

    public static Map<String, Function> convertFunctionsAndSamplers(Map<String, FunctionTemplate> functions,
                                                                    Map<String, DimensionApplicableNoiseSampler> samplers,
                                                                    ExpressionEnvironment environment)
    throws ParseException {
        Map<String, Function> functionMap = new Object2ObjectOpenHashMap<>();
        for(Map.Entry<String, FunctionTemplate> entry : functions.entrySet()) {
            try {
                functionMap.put(entry.getKey(), environment.defined(entry.getValue()));
            } catch(ParseException e) {
                throw new IllegalArgumentException(ExpressionEnvironment.explain("The function " + entry.getKey(), entry.getValue().getFunction(), e), e);
            }
        }
        samplers.forEach((id, sampler) -> {
            boolean flat = sampler.getDimensions() == 2;
            functionMap.put(id, environment.sampler(sampler.getSampler(), flat));
            functionMap.put(id + "Salted", flat ? new SaltedNoiseFunction2(sampler.getSampler()) : new SaltedNoiseFunction3(sampler.getSampler()));
        });
        return functionMap;
    }
}
