# Nhận diện cử chỉ trên bàn tay

Ứng dụng mẫu cho môn **Lập trình trên thiết bị di động**. Ứng dụng Android dùng Kotlin, CameraX và MediaPipe Gesture Recognizer để nhận diện một bàn tay qua camera. Màn hình hiển thị tên cử chỉ, điểm tin cậy và sơ đồ 21 điểm đặc trưng.

| Tư thế | Nhãn mô hình |
| --- | --- |
| Xòe bàn tay | `Open_Palm` |
| Nắm tay | `Closed_Fist` |
| Giơ ngón cái | `Thumb_Up` |
| Tạo chữ V | `Victory` |

## Môi trường

- Android Studio hỗ trợ Android Gradle Plugin 8.7.3. Đặt Gradle JDK thành JDK 17.
- Android SDK Platform API 35 và SDK Build-Tools 34.0.0. Cài trong SDK Manager.
- Điện thoại Android 7.0 trở lên (API 24) có camera. Bật **Tùy chọn nhà phát triển** và **Gỡ lỗi USB** để chạy từ Android Studio.
- Cần mạng ở lần Gradle Sync đầu tiên. Tệp mô hình đã có trong `app/src/main/assets/gesture_recognizer.task`. Ứng dụng xử lý khung hình trên thiết bị.

## Cài đặt và chạy trên Windows

1. Giải nén mã nguồn hoặc clone kho Git. Nếu có tệp Git bundle đi kèm ở thư mục hiện tại, chạy `git clone -b main NhanDienCuChi.bundle NhanDienCuChi-Git`.
2. Trong Android Studio chọn **Open** và mở thư mục dự án chứa `settings.gradle.kts`. Chờ **Gradle Sync** hoàn tất.
3. Nối điện thoại, chấp nhận yêu cầu gỡ lỗi USB và chọn thiết bị ở thanh công cụ.
4. Chọn cấu hình **app** rồi bấm **Run**. Mở ứng dụng và chọn **Bật camera**, sau đó cấp quyền camera.
5. Có thể dựng APK qua PowerShell từ thư mục dự án bằng `.\gradlew.bat assembleDebug`. Tệp APK ở `app/build/outputs/apk/debug/app-debug.apk`.

Máy ảo cần camera được ánh xạ tới webcam nếu muốn đưa tay thật vào khung hình. Khi thuyết trình, dùng điện thoại Android có camera để thử các tư thế.

## Kịch bản demo khoảng 5 phút

| Thao tác | Kết quả cần quan sát |
| --- | --- |
| Mở ứng dụng và cấp quyền camera | Camera xuất hiện. Nếu khung hình trống, thấy “Chưa thấy bàn tay”. |
| Xòe tay, nắm tay, giơ ngón cái, tạo chữ V | Nhãn tiếng Việt và điểm tin cậy cập nhật khi kết quả đạt ngưỡng. |
| Tắt rồi bật **Hiện sơ đồ bàn tay** | Sơ đồ các điểm ẩn rồi hiện. Kết quả nhận diện vẫn cập nhật. |
| Rút tay ra khỏi khung hình | Sơ đồ và nhãn cũ biến mất, xuất hiện “Chưa thấy bàn tay”. |
| Thử giơ riêng ngón trỏ | Nếu mô hình trả về lớp ngoài danh sách, ứng dụng báo “Chưa nhận diện được”. |

Giữ cả bàn tay trong khung hình, hướng lòng bàn tay về camera và giữ mỗi tư thế vài giây. Ghi lại điều kiện kiểm thử thực tế và tình huống dự đoán dao động.

## Cách hoạt động

- `MainActivity.kt` mở camera, xin quyền và cập nhật giao diện. CameraX dùng chiến lược `KEEP_ONLY_LATEST` để bỏ qua khung cũ khi bộ phân tích đang bận.
- CameraX đưa khung hình cho luồng xử lý nền. Ứng dụng xoay ảnh và lật ảnh camera trước, rồi gọi `recognizeForVideo` với dấu thời gian tăng dần.
- `Gesture.kt` ánh xạ bốn nhãn. Ứng dụng hiện tên cử chỉ khi nhãn hợp lệ và điểm đạt 65%. Điểm của mô hình mô tả dự đoán cho khung hình hiện tại.
- `HandPointsView.kt` vẽ sơ đồ 21 điểm trong phần kết quả khi có tay.

## Khi gặp lỗi

- **Thiếu SDK API 35**. Mở SDK Manager, cài **Android SDK Platform 35**. Trong **SDK Tools**, bật **Show Package Details** để chọn **Android SDK Build-Tools 34.0.0** nếu Gradle báo thiếu.
- **Gradle báo sai JDK**. Mở **Settings / Build, Execution, Deployment / Build Tools / Gradle** và chọn **Gradle JDK 17**.
- **Camera không mở**. Kiểm tra quyền Camera của ứng dụng trong Cài đặt. Trên máy ảo, kiểm tra cấu hình webcam. Khi có lỗi phân tích, xem Logcat theo thẻ `HandGesture`.

## Chia sẻ kho Git của nhóm

Tạo kho trống do nhóm quản lý. Trong bản clone từ bundle, dùng `git remote set-url origin "URL_KHO_GIT_CUA_NHOM"`, rồi chạy `git push -u origin main`. Thay URL mẫu bằng URL thật. Gửi giảng viên link có quyền đọc kèm hướng dẫn cài đặt.

## Tài liệu tham khảo

- [Android Developers — CameraX](https://developer.android.com/media/camera/camerax/architecture)
- [Android Developers — Chạy trên thiết bị thật](https://developer.android.com/studio/run/device)
- [Google AI Edge — MediaPipe Gesture Recognizer](https://developers.google.com/edge/mediapipe/solutions/vision/gesture_recognizer)
- [Tệp mô hình dựng sẵn của Google](https://storage.googleapis.com/mediapipe-models/gesture_recognizer/gesture_recognizer/float16/1/gesture_recognizer.task)
