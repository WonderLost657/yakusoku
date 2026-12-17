#![deny(unsafe_op_in_unsafe_fn)]

use jni::{
    objects::{JByteArray, JClass},
    sys::{JNI_ERR, JNI_VERSION_1_6},
    JNIEnv, JavaVM, NativeMethod,
};
use std::{
    ffi::c_void,
    panic::{catch_unwind, AssertUnwindSafe},
};

const INTERNAL: i32 = -6;
const INVALID: i32 = -2;
const LIMIT: i32 = -3;
const HEADER: usize = 52;
const MAX: usize = 5000;
const INPUT: usize = 196;
const OUTPUT: usize = 100;

fn guarded(f: impl FnOnce() -> Result<i32, i32>) -> i32 {
    match catch_unwind(AssertUnwindSafe(f)) {
        Ok(Ok(n)) | Ok(Err(n)) => n,
        Err(_) => INTERNAL,
    }
}

#[no_mangle]
pub extern "system" fn JNI_OnLoad(vm: JavaVM, _reserved: *mut c_void) -> i32 {
    let status = guarded(|| {
        let mut env = vm.get_env().map_err(|_| INTERNAL)?;
        env.register_native_methods(
            "eu/kanade/tachiyomi/velocity/VelocityJni",
            &[
                NativeMethod {
                    name: "capabilities".into(),
                    sig: "()J".into(),
                    fn_ptr: capabilities as *const () as *mut c_void,
                },
                NativeMethod {
                    name: "execute".into(),
                    sig: "([B[B)I".into(),
                    fn_ptr: execute as *const () as *mut c_void,
                },
            ],
        )
        .map_err(|_| INTERNAL)?;
        Ok(JNI_VERSION_1_6)
    });
    if status < 0 {
        JNI_ERR
    } else {
        status
    }
}

extern "system" fn capabilities(_: JNIEnv, _: JClass) -> i64 {
    // Minimum and maximum protocol, capability mask, algorithm and taxonomy.
    0x0101_0001_0001_0001
}

fn signed(bytes: &mut [u8]) -> &mut [i8] {
    // SAFETY: both byte types have alignment and size one and accept every bit
    // pattern. The unique borrow and its length/lifetime are unchanged.
    unsafe { std::slice::from_raw_parts_mut(bytes.as_mut_ptr().cast(), bytes.len()) }
}

fn buffer(len: usize) -> Result<Vec<u8>, i32> {
    let mut v = Vec::new();
    v.try_reserve_exact(len).map_err(|_| LIMIT)?;
    v.resize(len, 0);
    Ok(v)
}

extern "system" fn execute(env: JNIEnv, _: JClass, input: JByteArray, output: JByteArray) -> i32 {
    guarded(|| {
        if input.is_null()
            || output.is_null()
            || env.is_same_object(&input, &output).map_err(|_| INTERNAL)?
        {
            return Err(INVALID);
        }
        let n = env.get_array_length(&input).map_err(|_| INTERNAL)? as usize;
        let m = env.get_array_length(&output).map_err(|_| INTERNAL)? as usize;
        if n > HEADER + MAX * INPUT || m > HEADER + MAX * OUTPUT {
            return Err(LIMIT);
        }
        if n < HEADER || m < HEADER {
            return Err(INVALID);
        }
        let mut src = buffer(n)?;
        env.get_byte_array_region(&input, 0, signed(&mut src))
            .map_err(|_| INTERNAL)?;
        let mut dst = buffer(m)?;
        transform(&src, &mut dst)?;
        env.set_byte_array_region(&output, 0, signed(&mut dst))
            .map_err(|_| INTERNAL)?;
        Ok(m as i32)
    })
}

fn header(rows: usize, stride: usize, kind: u32) -> [u32; 13] {
    [
        0x314b4159,
        1,
        1,
        0,
        (rows * stride) as u32,
        rows as u32,
        1,
        1,
        1,
        kind,
        HEADER as u32,
        stride as u32,
        rows as u32,
    ]
}

fn transform(src: &[u8], dst: &mut [u8]) -> Result<(), i32> {
    if src.len() < HEADER {
        return Err(INVALID);
    }
    let mut fields = [0; 13];
    for (field, b) in fields.iter_mut().zip(src.as_chunks::<4>().0.iter()) {
        *field = u32::from_le_bytes(*b);
    }
    let rows = fields[5] as usize;
    if rows > MAX {
        return Err(LIMIT);
    }
    if fields[1] != 1 || fields[2] != 1 || fields[7] != 1 || fields[8] != 1 {
        return Err(-1);
    }
    if fields != header(rows, INPUT, 1)
        || src.len() != HEADER + rows * INPUT
        || dst.len() != HEADER + rows * OUTPUT
    {
        return Err(INVALID);
    }
    for (b, v) in dst
        .as_chunks_mut::<4>()
        .0
        .iter_mut()
        .zip(header(rows, OUTPUT, 2))
    {
        b.copy_from_slice(&v.to_le_bytes());
    }
    for (input, output) in src[HEADER..]
        .as_chunks::<INPUT>()
        .0
        .iter()
        .zip(dst[HEADER..].as_chunks_mut::<OUTPUT>().0.iter_mut())
    {
        row(input, output)?;
    }
    Ok(())
}

fn row(input: &[u8], output: &mut [u8]) -> Result<(), i32> {
    let count = u32::from_le_bytes(input[..4].try_into().unwrap()) as usize;
    if count > 24 || input[4 + count * 8..].iter().any(|&b| b != 0) {
        return Err(INVALID);
    }
    let mut weights = [0.0; 24];
    let mut values = [0.0; 24];
    for (weight, b) in weights[..count]
        .iter_mut()
        .zip(input[4..].as_chunks::<8>().0.iter())
    {
        *weight = f64::from_le_bytes(*b);
    }
    if !velocity_core::normalize(&weights[..count], &mut values[..count]) {
        return Err(INVALID);
    }
    output[..4].copy_from_slice(&input[..4]);
    for (b, v) in output[4..].as_chunks_mut::<4>().0.iter_mut().zip(values) {
        b.copy_from_slice(&v.to_le_bytes());
    }
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn panic_is_local() {
        assert_eq!(guarded(|| panic!("fixture")), INTERNAL);
    }
    #[test]
    fn rejects_short() {
        assert_eq!(transform(&[0; 51], &mut []), Err(INVALID));
    }
    #[test]
    fn canonical_frame_only() {
        let mut src = vec![0; HEADER + INPUT];
        for (b, n) in src
            .as_chunks_mut::<4>()
            .0
            .iter_mut()
            .zip(header(1, INPUT, 1))
        {
            b.copy_from_slice(&n.to_le_bytes());
        }
        src[HEADER] = 1;
        src[HEADER + 4..HEADER + 12].copy_from_slice(&1f64.to_le_bytes());
        let mut dst = [0; HEADER + OUTPUT];
        assert_eq!(transform(&src, &mut dst), Ok(()));
        assert_eq!(&dst[HEADER + 4..HEADER + 8], &1f32.to_le_bytes());
        for i in 0..src.len() {
            assert!(transform(&src[..i], &mut dst).is_err());
        }
        for i in 0..HEADER {
            src[i] ^= 255;
            assert!(transform(&src, &mut dst).is_err());
            src[i] ^= 255;
        }
        assert!(transform(&src, &mut dst[1..]).is_err());
        src[HEADER] = 255;
        assert!(transform(&src, &mut dst).is_err());
        src[HEADER] = 0;
        assert!(transform(&src, &mut dst).is_err());
    }
}
