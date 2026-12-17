#![forbid(unsafe_code)]

/// Positive maxima in first-feature order, after Kotlin taxonomy resolution.
pub fn normalize(weights: &[f64], result: &mut [f32]) -> bool {
    if weights.len() != result.len() || weights.len() > 24 {
        return false;
    }
    let mut sum = 0.0;
    for &weight in weights {
        if !(weight > 0.0 && weight <= 1.0) {
            return false;
        }
        sum += weight * weight;
    }
    if !weights.is_empty() && sum == 0.0 {
        return false;
    }
    let norm = sum.sqrt();
    for (out, &weight) in result.iter_mut().zip(weights) {
        *out = (weight / norm) as f32;
    }
    true
}
