---
description: Thực hiện đúng 1 task trong TASKS.md theo quy chuẩn BlueMoon
---
1. Đọc `AGENTS.md`, `TASKS.md`, `SPEC.md`, `ARCHITECTURE.md` và `docs/openapi.yaml`.
2. Xác định đúng task được yêu cầu trong `TASKS.md`, kiểm tra nhánh Git hiện tại và danh sách File Ownership.
3. Xuất Implementation Plan liệt kê các file sẽ tạo/sửa và luồng xử lý chính. Chờ duyệt trước khi viết code.
4. Chỉ triển khai phạm vi Phase 1, tuyệt đối không thêm tính năng Phase 2/3, không cài package ngoài whitelist, không chạm file ngoài File Ownership.
5. Viết đủ test theo Definition of Done, chạy build/test xác minh xanh rồi mới báo hoàn thành.