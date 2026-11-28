package app.localmind.assistant.data.inference

import app.localmind.assistant.domain.tools.Calculator
import javax.inject.Inject
import javax.inject.Singleton

data class CalculationResult(
    val expression: String,
    val numericResult: Double,
    val formattedResult: String
)

/**
 * Deterministic calculator tool for the Math Tutor and General Assistant so arithmetic is never
 * guessed or hallucinated. (1.55) It used to have its own parser that knew only + − × ÷ ^ on plain
 * numbers; it now asks the same engine as the offline tools ([Calculator], domain/math), so both
 * model engines get the same, fuller answers.
 */
@Singleton
class DeterministicCalculatorTool @Inject constructor() {

    fun tryEvaluateArithmetic(prompt: String): CalculationResult? =
        Calculator.find(prompt)?.let { CalculationResult(it.expression, it.value, it.formatted) }

    fun evaluateSimpleExpression(expr: String): Double = Calculator.evaluate(expr)
}

/**
 * Separate symbolic-math integration interface reserved for future on-device CAS implementation.
 */
interface SymbolicMathEngine {
    suspend fun simplifyExpression(latexOrAscii: String): Result<String>
    suspend fun verifyAlgebraicStep(previousStep: String, candidateStep: String): Result<Boolean>
}
