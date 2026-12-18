// Host benchmark only. The APK never links this example.
#![deny(unsafe_code)]
use jni::{
    objects::{JClass, JIntArray},
    JNIEnv,
};
use std::{
    panic::{catch_unwind, AssertUnwindSafe},
    time::Instant,
};

const WIDTH: usize = 53;
fn float(x: i32) -> f32 {
    f32::from_bits(x as u32)
}
fn unit(x: i32) -> bool {
    (0.0..=1.0).contains(&float(x))
}

fn batch(input: &[i32]) -> Option<Vec<i32>> {
    if input.len() < 5 || !(input.len() - 4).is_multiple_of(WIDTH) {
        return None;
    }
    let rows = input[4..].as_chunks::<WIDTH>().0;
    let n = rows.len();
    let limit = input[0] as usize;
    let cap = input[1];
    let lambda = float(input[2]) as f64;
    let floor = float(input[3]);
    if n > 120 || limit > n || cap < 1 || !unit(input[2]) || !unit(input[3]) {
        return None;
    }
    for r in rows {
        if !unit(r[0])
            || !unit(r[1])
            || !(0..=120).contains(&r[2])
            || !(0..120).contains(&r[3])
            || !(0..=24).contains(&r[4])
        {
            return None;
        }
        for pair in r[5..5 + 2 * r[4] as usize].as_chunks::<2>().0 {
            if !(1..=2880).contains(&pair[0]) || !unit(pair[1]) {
                return None;
            }
        }
    }
    let relevant = rows.iter().any(|r| float(r[0]) >= floor);
    let mut counts = [0; 121];
    let mut sims = [0.0_f64; 120];
    let mut used = [false; 120];
    let mut out = Vec::with_capacity(limit * 2);
    for _ in 0..limit {
        let mut best = n;
        let mut high = f64::NEG_INFINITY;
        let mut adj = 0.0;
        for (i, r) in rows.iter().enumerate() {
            if used[i] || counts[r[2] as usize] >= cap {
                continue;
            }
            let above = float(r[0]) >= floor;
            let boost = if above {
                0.05 * float(r[1]) as f64
            } else {
                0.0
            };
            let loss = (1.0 - lambda) * sims[i];
            let value = lambda * (float(r[0]) as f64 + boost)
                - loss
                - if relevant && !above { 0.25 } else { 0.0 };
            if value > high + 1e-9
                || ((value - high).abs() <= 1e-9 && best < n && r[3] < rows[best][3])
            {
                best = i;
                high = value;
                adj = (boost - loss) as f32;
            }
        }
        if best == n {
            best = used[..n].iter().position(|x| !*x)?;
            adj = -0.1
        }
        used[best] = true;
        out.extend([best as i32, adj.to_bits() as i32]);
        let b = &rows[best];
        counts[b[2] as usize] += 1;
        for (i, r) in rows.iter().enumerate() {
            if used[i] {
                continue;
            }
            let mut dot = 0.0_f64;
            for a in r[5..5 + 2 * r[4] as usize].as_chunks::<2>().0 {
                if let Some(x) = b[5..5 + 2 * b[4] as usize]
                    .as_chunks::<2>()
                    .0
                    .iter()
                    .find(|x| x[0] == a[0])
                {
                    dot += (float(a[1]) * float(x[1])) as f64;
                }
            }
            let same = r[2] != 0 && r[2] == b[2];
            sims[i] = sims[i].max(0.65 * dot.min(1.0) + if same { 0.35 } else { 0.0 });
        }
    }
    Some(out)
}

// SAFETY: This unique symbol matches the host test method and JNI ABI.
#[allow(unsafe_code)]
#[no_mangle]
pub extern "system" fn Java_tachiyomi_domain_tasterank_service_HostMmr_run(
    env: JNIEnv,
    _: JClass,
    src: JIntArray,
    dst: JIntArray,
) -> i64 {
    catch_unwind(AssertUnwindSafe(|| {
        if src.is_null() || dst.is_null() {
            return None;
        }
        let len = env.get_array_length(&src).ok()? as usize;
        if len > 4 + 120 * WIDTH {
            return None;
        }
        let mut data = vec![0; len];
        env.get_int_array_region(&src, 0, &mut data).ok()?;
        let start = Instant::now();
        let out = batch(&data)?;
        let ns = start.elapsed().as_nanos() as i64;
        if env.get_array_length(&dst).ok()? as usize != out.len() {
            return None;
        }
        env.set_int_array_region(&dst, 0, &out).ok()?;
        Some(ns)
    }))
    .ok()
    .flatten()
    .unwrap_or(-1)
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn ties_cap_and_deferred_order() {
        let mut input = vec![3, 1, 0.78f32.to_bits() as i32, 0];
        for (root, tie) in [(1, 1), (1, 0), (2, 2)] {
            let mut row = [0; WIDTH];
            row[0] = 0.5f32.to_bits() as i32;
            row[2] = root;
            row[3] = tie;
            input.extend(row);
        }
        assert_eq!(
            batch(&input).unwrap(),
            [1, 0, 2, 0, 0, (-0.1f32).to_bits() as i32]
        );
    }
    #[test]
    fn reject_invalid_frames() {
        let mut input = vec![0; 4 + WIDTH];
        input[0] = 1;
        input[1] = 1;
        assert!(batch(&input).is_some());
        input[8] = 25;
        assert!(batch(&input).is_none());
        input[8] = 0;
        input[4] = f32::NAN.to_bits() as i32;
        assert!(batch(&input).is_none());
        assert!(batch(&input[..5]).is_none());
        assert!(batch(&vec![0; 4 + 121 * WIDTH]).is_none());
    }
}
