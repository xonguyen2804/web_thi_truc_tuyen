# OnlineExam và PBL4 Load Balancer

Hệ thống thi trực tuyến chạy trên Spring Boot và Tomcat. Java Gateway nhận
HTTPS và phân phối request đến ba node `app-a`, `app-b`, `app-c`.
Các node dùng chung MariaDB và chia sẻ session qua Tomcat cluster.

Hướng dẫn này chạy trên Windows bằng PowerShell.

## 1. Chuẩn bị

Cài Git, Docker Desktop ở chế độ Linux containers và JDK 21 để dùng `keytool`.
Maven chạy trong Docker khi build ứng dụng.

```powershell
docker info --format '{{.OSType}}'
docker compose version
keytool -help
```

Docker phải trả về `linux`.

## 2. Clone hai repo cạnh nhau

Chạy từ thư mục cha mà bạn muốn lưu hai repo:

```powershell
git clone --branch feature/connection-pool https://github.com/anhdut24tkhdl/PBL4_LoadBlancer.git PBL4_LoadBlancer
git clone --branch feature/fix https://github.com/xonguyen2804/web_thi_truc_tuyen.git web_thi_truc_tuyen

Set-Location .\web_thi_truc_tuyen
Copy-Item .\.env.example .\.env
New-Item -ItemType Directory -Force .\private | Out-Null
```

Sau khi hai pull request được merge, cập nhật tên branch trong hai lệnh
clone theo branch mà nhóm chọn để phát hành.

## 3. Tạo chứng chỉ HTTPS local

Chạy các lệnh dưới đây và nhập mật khẩu keystore khi được hỏi:

```powershell
keytool -genkeypair -alias gateway -keyalg RSA -keysize 2048 -validity 365 -storetype PKCS12 -keystore .\private\gateway-local.p12 -dname "CN=localhost" -ext "SAN=dns:localhost,ip:127.0.0.1" -ext "EKU=serverAuth"

keytool -exportcert -alias gateway -storetype PKCS12 -keystore .\private\gateway-local.p12 -file .\private\gateway-local.cer

certutil -user -addstore Root .\private\gateway-local.cer
```

Chỉ thêm file `.cer` mà bạn vừa tự tạo vào kho tin cậy của tài khoản Windows.
File `.p12` chứa khóa riêng và được Gateway đọc khi khởi động.

Mở `.env`, điền `DB_ROOT_PASSWORD`, `DB_APP_PASSWORD` và
`GATEWAY_TLS_PASSWORD`. Ba đường dẫn trong `.env.example` dùng được nếu
bạn clone đúng cấu trúc ở bước 2. Dùng đúng mật khẩu vừa đặt cho keystore.

## 4. Build và khởi động

```powershell
docker compose config --quiet
docker compose up -d --build --wait --wait-timeout 240
docker compose ps
```

Lần đầu, MariaDB nhập `docker/init/onlineexam.schema.sql` vào volume mới.
Schema chứa cấu trúc bảng và ba vai trò của ứng dụng.

## 5. Tạo tài khoản quản trị đầu tiên

Chạy trong PowerShell tương tác sau khi `app-a` báo healthy:

```powershell
docker compose exec app-a java -cp '/usr/local/tomcat/webapps/OnlineExam/WEB-INF/classes:/usr/local/tomcat/webapps/OnlineExam/WEB-INF/lib/*' com.onlineexam.util.CreateLocalAdmin
```

Nhập tên đăng nhập và mật khẩu bạn tự chọn. Mở
[OnlineExam](https://localhost:5000/OnlineExam/), đăng nhập bằng tài khoản đó,
rồi dùng trang quản trị để tạo tài khoản giáo viên và học sinh.

Kiểm tra ba backend bằng API dashboard (truyền token đã đặt trong `.env`):

```powershell
$headers = @{ Authorization = "Bearer <DASHBOARD_ADMIN_TOKEN>" }
(Invoke-RestMethod 'http://localhost:5005/api/servers' -Headers $headers) |
    Format-Table name, host, alive, totalRequests
```

Mở trực tiếp giao diện Dashboard tại `http://localhost:5005/` (hoặc qua SSH Tunnel khi chạy trên Azure) và nhập Admin Token vào ô xác thực.
Sau khi khởi động xong, API cần hiện `app-a:8080`, `app-b:8080`
và `app-c:8080` với `alive: True`.

## 6. Triển khai lên Azure VM cho người dùng Internet

1. **Tạo chứng chỉ HTTPS khớp IP Public / Domain của Azure VM:**

```bash
keytool -genkeypair -alias gateway -keyalg RSA -keysize 2048 -validity 365 \
  -storetype PKCS12 -keystore ./private/gateway-local.p12 \
  -dname "CN=<AZURE_PUBLIC_IP_OR_DOMAIN>" \
  -ext "SAN=ip:<AZURE_PUBLIC_IP>,dns:localhost,ip:127.0.0.1" -ext "EKU=serverAuth"
```

2. **Cấu hình `.env` trên Azure VM:** đặt mật khẩu mạnh cho `DB_ROOT_PASSWORD`, `DB_APP_PASSWORD`, `GATEWAY_TLS_PASSWORD`, `DASHBOARD_ADMIN_TOKEN` (và giữ `GATEWAY_PUBLISH_HOST=0.0.0.0` hoặc bỏ trống để mặc định `0.0.0.0`).
3. **Cấu hình Azure Network Security Group (NSG):**
   - **Allow Inbound TCP `5000`** (Source: `Any`) để học sinh/giáo viên truy cập `https://<AZURE_PUBLIC_IP>:5000/OnlineExam/`.
   - **Allow Inbound TCP `22`** (Source: chỉ IP Admin, dùng SSH Key, tắt đăng nhập mật khẩu trên VM).
   - **KHÔNG mở** các cổng `5005` (Dashboard), `3306` (MariaDB), `8080` (Backend Tomcat) ra Internet.
4. **Khởi chạy cụm Docker trên Azure VM:**

```bash
docker compose up -d --build --wait --wait-timeout 240
```

5. **Truy cập Dashboard an toàn từ máy Admin bằng SSH Tunnel:**

```bash
ssh -L 5005:127.0.0.1:5005 azureuser@<AZURE_PUBLIC_IP>
```

Sau khi mở tunnel, truy cập `http://localhost:5005/` trên trình duyệt máy Admin và nhập `DASHBOARD_ADMIN_TOKEN`.

## 7. Chạy lại, xem log và dừng cụm

```powershell
docker compose up -d --no-build
docker compose logs -f --tail 50 gateway app-a app-b app-c
docker compose down
```

Bấm `Ctrl+C` để thoát chế độ theo dõi log, rồi mới chạy lệnh tiếp theo.
`docker compose down` dừng cụm và giữ volume MariaDB cho lần chạy sau.

Để thử node C dừng và phục hồi:

```powershell
docker compose stop app-c
docker compose start app-c
```

Để đổi thuật toán, sửa `loadbalancer.algorithm` trong
`docker/gateway.properties`, rồi chạy:

```powershell
docker compose up -d --no-deps --force-recreate gateway
```

Các giá trị hợp lệ gồm `round_robin`, `least_connection`,
`weighted_least_connection`, `dynamic`, `adaptive` và `peak_ewma`.

## Xử lý lỗi thường gặp

| Triệu chứng | Kiểm tra |
|---|---|
| Compose không tìm thấy cấu hình | Terminal phải ở thư mục `web_thi_truc_tuyen`. |
| Thiếu biến môi trường | Tạo `.env` cạnh `compose.yaml` và điền đủ ba mật khẩu. |
| Gateway báo lỗi keystore | Kiểm tra đường dẫn trỏ tới tệp `.p12` thật và mật khẩu khớp. |
| Trình duyệt báo lỗi chứng chỉ | Kiểm tra `.cer` đã được tin cậy và truy cập đúng `https://localhost:5000`. |
| Gateway khởi động nhưng web chưa mở | Chạy `docker compose ps` và `docker compose logs --tail 80 gateway app-a db`. |

Giữ `.env`, thư mục `private`, dump có dữ liệu người dùng và log ngoài Git.