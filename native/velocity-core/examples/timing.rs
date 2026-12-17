use std::{hint::black_box, time::Instant};

fn main() {
    for n in [0, 1, 100, 240, 1000, 5000] {
        let mut times = Vec::new();
        let mut results = vec![[0.0; 2]; n];
        for sample in 0..50 {
            let start = Instant::now();
            for out in &mut results {
                assert!(velocity_core::normalize(black_box(&[0.375, 0.5]), out));
            }
            let elapsed = start.elapsed().as_nanos();
            assert!(black_box(&results).iter().all(|r| *r == [0.6, 0.8]));
            if sample >= 10 {
                times.push(elapsed)
            }
        }
        times.sort_unstable();
        println!(
            "{n} rows, ns median {} p95 {}",
            (times[19] + times[20]) / 2,
            times[37]
        );
    }
}
