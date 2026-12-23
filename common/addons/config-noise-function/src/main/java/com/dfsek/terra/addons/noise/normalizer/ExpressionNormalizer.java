package com.dfsek.terra.addons.noise.normalizer;

import com.dfsek.paralithic.Expression;
import com.dfsek.paralithic.eval.tokenizer.ParseException;
import com.dfsek.paralithic.functions.Function;
import com.dfsek.terra.addons.noise.paralithic.ExpressionEnvironment;
import com.dfsek.terra.api.noise.NoiseSampler;

import java.util.Map;


public class ExpressionNormalizer extends Normalizer {
  
  private final Expression expression;
  
  public ExpressionNormalizer(NoiseSampler sampler, Map<String, Function> functions, String eq, Map<String, Double> vars, ExpressionEnvironment environment)
    throws ParseException {
    super(sampler);
    
    // 'in' was used as the invocation variable but conflicts with
    // the new 'in' keyword in Paralithic used to denote the end of a let
    // expression. To maintain backwards compatibility but also enable the use
    // of let expressions, if they're enabled then use the longer 'input'
    // invocation variable instead.
    expression = environment.compile(eq, functions, vars, environment.options().useLetExpressions() ? "input" : "in");
  }
  
  @Override
  public double normalize(double in) {
    return expression.evaluate(Expression.DEFAULT_CONTEXT, in);
  }
}
