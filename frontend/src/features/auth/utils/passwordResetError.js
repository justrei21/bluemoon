export function passwordResetErrorMessage(error, fallback) {
  const status = error?.response?.status;
  if (status === 429) {
    return 'Bạn đã thử quá nhiều lần. Vui lòng đợi ít phút rồi thử lại.';
  }
  if (status === 400) {
    return error?.response?.data?.error?.code === 'VALIDATION_ERROR'
      ? 'Thông tin chưa hợp lệ, vui lòng kiểm tra lại.'
      : 'Mã OTP không đúng, đã hết hạn hoặc đã được sử dụng. Vui lòng yêu cầu mã mới.';
  }
  if (!error?.response) {
    return 'Không kết nối được máy chủ. Vui lòng thử lại.';
  }
  return fallback;
}
