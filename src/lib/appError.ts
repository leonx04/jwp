/** Lỗi do Rust trả về (xem `core/error.rs`): `code` ổn định, `detail` chỉ để chẩn đoán. */
export interface AppError {
  code: string;
  detail: string;
}

export function isAppError(value: unknown): value is AppError {
  return (
    typeof value === 'object' &&
    value !== null &&
    typeof (value as AppError).code === 'string' &&
    typeof (value as AppError).detail === 'string'
  );
}

/** Mã lỗi để dịch qua namespace `errors`; lỗi lạ rơi về `unknown`. */
export function errorCode(value: unknown): string {
  return isAppError(value) ? value.code : 'unknown';
}
