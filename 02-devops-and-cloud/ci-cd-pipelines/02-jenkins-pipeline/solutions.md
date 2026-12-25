# CICD-02 · Đáp án — Jenkins

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

runner → agent · workflow file → Jenkinsfile · job → stage (với agent riêng) · step → step · `needs` → thứ tự stage / `parallel` · artifact giữa job → `stash`/`unstash` (lâu dài: `archiveArtifacts`) · composite action → shared library · `secrets.X` → `withCredentials` · `if: always()` → `post { always { } }` · `timeout-minutes` → `options { timeout }`.
</details>

### E2
<details><summary>Xem đáp án</summary>

`sh`: agent. `readFile`: đọc ở agent, nội dung chuyển về bộ nhớ controller. `JsonSlurper` và vòng `for`: **controller**. `docker.build`: gọi `sh docker build` nên ở agent. Vì vậy xử lý JSON lớn nên bằng `sh 'jq …'`.
</details>

### E3
<details><summary>Xem đáp án</summary>

Mật khẩu nằm thẳng trong git; nháy kép chèn TOKEN vào lệnh; `CHANGE_TITLE` do người mở PR đặt, chèn vào shell là chạy lệnh tùy ý; `agent any` có thể chạy trên controller. Sửa: credential; `sh 'curl -H "Authorization: Bearer $TOKEN" …'`; `sh 'echo "$CHANGE_TITLE"'`.
</details>

### E4
<details><summary>Xem đáp án</summary>

Mất: cấu hình controller, credential, phân quyền, định nghĩa job tạo tay, lịch sử build, số thứ tự build. Với JCasC + sao lưu: chỉ mất những gì phát sinh từ lần sao lưu cuối. Credential nên lấy từ Vault lúc khởi động để không phụ thuộc bản sao lưu.
</details>

### E5
<details><summary>Xem đáp án</summary>

Job tạo tự động nhờ plugin Job DSL trong phần `jobs:` của JCasC. Nếu dựng lại mà phải bấm "Approve script" thì đó là trạng thái ngầm chưa nằm trong git: viết lại đoạn Groovy để không cần duyệt, hoặc đưa vào thư viện tin cậy.
</details>

### E6
<details><summary>Xem đáp án</summary>

`vars/javaService.groovy` chứa `def call(Map config) { pipeline { … } }`. Tham số bắt buộc thì kiểm tra ngay đầu và báo lỗi rõ. Ghim bằng tag git. Thử thay đổi: một dự án mẫu dùng `@Library('ci-lib@ten-nhanh')`.
</details>

### E7
<details><summary>Xem đáp án</summary>

(1) Chép nguyên shell vào `ci/build.sh` trong repo, job cũ gọi file đó. (2) Tách build khỏi deploy. (3) Tạo Jenkinsfile gọi `ci/build.sh`, chạy song song, **chưa** deploy; so EAR của hai bên bằng cách giải nén và so hash từng class (timestamp trong file nén làm hash tổng khác nhau). (4) Cho pipeline mới deploy lên môi trường thử. (5) Chuyển production, giữ job cũ ở trạng thái tắt vài tuần. (6) Xóa.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Plugin mới đòi core mới hơn; "Update all" không xét bản core đang chạy đúng cách trong mọi trường hợp. Plugin 9 tháng tuổi không hiểu cú pháp mà job đang dùng. Chép `jobs/` + `config.xml` là thiếu phần còn lại.
2. Credential mã hóa bằng khóa trong `JENKINS_HOME/secrets/` (`master.key`, `hudson.util.Secret`). Sao lưu phần này phải *riêng và được bảo vệ*, vì có nó cùng `credentials.xml` là đọc được mọi secret.
3. `plugins.txt` có version trong git → dựng Jenkins thử từ image → chạy vài pipeline đại diện → thay bản chính bằng image mới → còn nguyên image cũ để quay lại. Core LTS trước, plugin sau. Nhỏ và thường xuyên, mỗi tháng một lần.
4. Snapshot volume hằng ngày (cả `secrets/`), lưu nơi khác, giữ 14 bản. Khôi phục = image + snapshot. Diễn tập mỗi quý, bấm giờ, người làm *không phải* người thường quản Jenkins.
5. `scripts/deploy.sh` chạy được từ máy của người có quyền, quy trình viết trong runbook, có hai người xác nhận và ghi nhật ký. Đây là lý do logic deploy không nên nằm trong Groovy.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Groovy ở controller, `sh` ở agent. Tính toán nặng trong Groovy làm chậm mọi người.
2. Để shell đọc biến môi trường, tránh Groovy chèn secret vào chuỗi lệnh.
3. Lặp lại giữa các repo. Không ghim thì một commit sai làm hỏng tất cả.
4. Mạng cách ly; cạnh hạ tầng nội bộ; đã đầu tư sẵn và có người giữ.
5. Image + `plugins.txt` + `jenkins.yaml` + credential (Vault hoặc sao lưu `secrets/`) + repo chứa Jenkinsfile.
</details>
