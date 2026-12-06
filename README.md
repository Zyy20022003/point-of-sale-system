# Thu ngân POS

Ứng dụng thu ngân Android bằng Java và Room cho quán ăn, quán cà phê và cửa hàng đồ uống. Dữ liệu đơn hàng và ảnh sản phẩm nằm trên thiết bị. Tài khoản và dữ liệu được lưu trên từng thiết bị. Ứng dụng hoạt động ngoại tuyến.

## Mở và chạy dự án

1. Mở thư mục repository trong Android Studio. Cài Android SDK Platform 36 và SDK Build-Tools 35.0.0 nếu IDE yêu cầu.
2. Chọn JDK 17 cho Gradle, rồi đồng bộ dự án. Gradle Wrapper sử dụng Gradle 8.11.1.
3. Chọn thiết bị hoặc emulator chạy Android 8.0 (API 26) trở lên và chạy cấu hình `app`.

Có thể build và kiểm tra qua dòng lệnh nếu JDK và Android SDK đã được cấu hình.

```bash
./gradlew assembleDebug testDebugUnitTest lintDebug
./gradlew connectedDebugAndroidTest
```

Lệnh thứ hai cần thiết bị hoặc emulator đang kết nối. Trên Windows, dùng `gradlew.bat`. APK debug được tạo tại `app/build/outputs/apk/debug/app-debug.apk`. Có thể cài APK qua Android Studio hoặc bằng `adb install -r app/build/outputs/apk/debug/app-debug.apk`.

## Sử dụng

1. Khi mở ứng dụng lần đầu, đăng ký tài khoản **Chủ cửa hàng**. Trong **Tổng quan → Tạo tài khoản nhân viên**, nhập tên và mật khẩu cho từng nhân viên. Chủ và nhân viên dùng chung màn hình đăng nhập.
2. Chủ cửa hàng vào **Thực đơn**, tạo danh mục rồi thêm món và giá bằng VNĐ. Có thể chọn ảnh từ thư viện, thay ảnh hoặc dùng ảnh mặc định.
3. Vào **Bán hàng → Chọn bàn**, chọn bàn đã dùng hoặc nhập tên bàn mới. Dùng **Tại quầy** cho đơn không gắn bàn. Nhấn thẻ món để thêm vào đơn của bàn đang chọn. Có thể chuyển bàn rồi quay lại đơn đang mở.
4. Mở giỏ của bàn, kiểm tra số lượng rồi chọn **Thanh toán → In hóa đơn**. Hóa đơn có tên bàn, mã đơn, món, số lượng, đơn giá, thành tiền và tổng cộng. Với đơn chưa thanh toán có tổng dương, QR xuất hiện khi chủ cửa hàng đã cấu hình VietQR. Chọn máy in được Android hỗ trợ hoặc chọn **Lưu dưới dạng PDF** trong hộp thoại in.
5. Xác nhận thanh toán sau khi đã nhận tiền. Từ chi tiết đơn đã thanh toán trong **Lịch sử**, có thể in lại hóa đơn có thông tin thanh toán. Các đơn của bản cũ xuất hiện dưới nhãn **Tại quầy**.
6. Dùng **Lịch sử** để lọc đơn theo mã, ngày tạo hoặc trạng thái. Dùng **Thống kê** để xem doanh thu theo ngày, tháng hoặc năm theo giờ Việt Nam. Doanh thu ghi nhận theo thời điểm thanh toán thành công.

Ảnh đại diện được sao chép vào bộ nhớ riêng để có thể xem offline. Giới hạn mỗi ảnh là 25 MB. Xóa dữ liệu ứng dụng bằng cài đặt Android sẽ xóa dữ liệu được lưu trên thiết bị.

### Gọi món qua QR trên điện thoại

1. Kết nối POS và điện thoại của khách vào cùng mạng Wi-Fi của cửa hàng. Mạng cần cho phép hai thiết bị kết nối với nhau. POS chạy máy chủ HTTP nội bộ ở cổng 8765.
2. Chủ cửa hàng mở **Tổng quan → QR gọi món tại bàn**, nhập đúng tên bàn và chọn **Tạo QR**. Chọn **In QR** để đặt mã tại bàn. QR liên kết trực tiếp với bàn. VietQR ở màn hình thanh toán dùng riêng để chuyển tiền.
3. Khách quét QR bằng điện thoại, mở liên kết trong trình duyệt, chọn món và số lượng, nhập ghi chú rồi bấm **Gửi món**. Khách dùng trang web với quyền xem thực đơn của bàn và gửi yêu cầu. Máy chủ đọc giá từ cơ sở dữ liệu POS và từ chối các yêu cầu sửa thực đơn qua HTTP. Chủ cửa hàng quản lý món và giá trong ứng dụng Android sau khi đăng nhập.
4. Nhân viên mở **Yêu cầu gọi món** từ **Tổng quan** hoặc **Bán hàng**. Xem tên bàn, số lượng và ghi chú trước khi xác nhận hoặc từ chối. Khi xác nhận, món và ghi chú được gắn vào đơn đang mở của bàn. Nhân viên tiếp tục thanh toán từ màn hình **Bán hàng**.
5. Giữ POS đang chạy trong lúc phục vụ. Nếu Android dừng ứng dụng, chủ cửa hàng mở lại mục **QR gọi món tại bàn** và chọn **Tạo QR** để khởi động trang web. Khi địa chỉ IP của POS thay đổi, in lại QR hoặc đặt địa chỉ IP cố định bằng cấu hình mạng cửa hàng.

### Khách tự gọi món

Từ màn hình đăng nhập, chọn **Khách hàng gọi món** để xem thực đơn. Chạm món muốn gọi, mở **Xem món đã chọn**, nhập tên bàn theo biển trên bàn rồi chọn **Gửi món**. Khách có thể chỉnh số lượng đã chọn trước khi gửi. Nhân viên mở đơn của bàn trong **Bán hàng** để phục vụ và thanh toán. Luồng này dùng dữ liệu trên cùng thiết bị POS, dành cho điện thoại hoặc máy tính bảng của cửa hàng đưa cho khách.

## Dữ liệu và kiểm thử

Schema Room ban đầu nằm trong `app/schemas/`. Khi nâng cấp schema đã phát hành, bổ sung Room Migration và kiểm thử trên dữ liệu phiên bản trước. Các bài kiểm thử JVM dùng JUnit và Robolectric cho phép kiểm tra tính tiền, Room và một số luồng giao diện mà không cần thiết bị.

## VietQR và thực đơn mẫu

- Vào **Tổng quan → Cấu hình VietQR** và nhập mã BIN 6 chữ số của ngân hàng cùng số tài khoản nhận. Tại màn hình **Thanh toán**, chọn **Hiện mã VietQR** để khách quét mã chứa số tiền và nội dung của đơn. Kiểm tra tên người nhận trong ứng dụng ngân hàng và chỉ xác nhận trong POS sau khi đã nhận đủ tiền.
- Vào **Tổng quan → Tạo dữ liệu mẫu** để thêm 2 danh mục và 6 món có nhãn `[Mẫu]`. Có thể bấm lại mà không tạo bản sao của những món mẫu đang có. Thực đơn mẫu không tạo sẵn giao dịch hay doanh thu. Nếu cần thử ghi nhận thanh toán và thống kê, hãy dùng bản cài riêng vì đơn thanh toán thử được lưu như các đơn khác.
