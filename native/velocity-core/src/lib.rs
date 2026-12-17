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

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn pair_and_limits() {
        let pair: Vec<f64> = include_str!("../../fixtures/pair.txt")
            .split_whitespace()
            .map(|s| s.parse().unwrap())
            .collect();
        let mut out = [0.0; 2];
        assert!(normalize(&pair[..2], &mut out));
        assert_eq!(out, [pair[2] as f32, pair[3] as f32]);
        assert!(normalize(&[], &mut []));
        assert!(normalize(&[1.0; 24], &mut [0.0; 24]));
        assert!(!normalize(&[1.0; 25], &mut [0.0; 25]));
        for value in [0.0, -1.0, 1.01, f64::NAN, f64::INFINITY, f64::MIN_POSITIVE] {
            assert!(!normalize(&[value], &mut [0.0]));
        }
    }
}
