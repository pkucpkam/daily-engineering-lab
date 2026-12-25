# CICD-02 · Bài tập — Jenkins

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Dịch thuật ngữ
Tìm thứ tương ứng trong Jenkins cho: runner, workflow file, job, step, `needs`, artifact giữa job, composite action/reusable workflow, `secrets.X`, `if: always()`, `timeout-minutes`.

### E2. Chạy ở đâu?
Mỗi dòng chạy ở controller hay agent: `sh 'mvn verify'` · `def x = readFile('big.json')` · `new groovy.json.JsonSlurper().parseText(x)` · `docker.build(...)` · `for (i in 1..1000000) {}`.

### E3. Tìm lỗi bảo mật
```groovy
pipeline { agent any
  environment { DB_PASS = 'S3cret!' }
  stages { stage('x') { steps {
    withCredentials([string(credentialsId: 'token', variable: 'TOKEN')]) {
      sh "curl -H 'Authorization: Bearer ${TOKEN}' https://api"
    }
    sh "echo ${env.CHANGE_TITLE}"
  } } } }
```

### E4. Mất gì?
Máy Jenkins hỏng, chỉ còn repo git (có Jenkinsfile) và danh sách plugin. Liệt kê những gì mất. Với JCasC + sao lưu `JENKINS_HOME`, còn mất gì?

## 🟡 L2 — Apply
### E5. Jenkins dựng lại được
Làm [lab/](./lab/README.md).
- [ ] Xóa container và volume, dựng lại, job xuất hiện và chạy xanh mà không bấm gì trong giao diện cấu hình.

### E6. Shared library
Tách Jenkinsfile của lab thành `javaService(...)`. Hai dự án mẫu dùng chung, mỗi Jenkinsfile ≤ 5 dòng.
- [ ] Ghim version; chứng minh sửa thư viện ở nhánh khác không ảnh hưởng.

### E7. Cứu job viết tay
Một job Freestyle 60 dòng shell (checkout SVN, build Ant, scp EAR, restart JBoss). Viết kế hoạch đưa về Jenkinsfile theo từng bước nhỏ, mỗi bước chạy song song được với job cũ.
- [ ] Nêu cách so kết quả của hai job.

## 🔴 L3 — Deep
### E8. Đêm nâng cấp
```text
22:00 Quản trị viên bấm "Update all" (37 plugin), restart
22:06 Jenkins không lên: "Failed Loading plugin workflow-cps … requires Jenkins 2.479 or later"
22:40 Khôi phục thư mục plugins từ bản sao lưu 9 tháng trước → lên, nhưng 60 job lỗi cú pháp
23:30 Dựng máy mới, chép jobs/ và config.xml → mọi credential báo "could not decrypt"
Ngày hôm sau: 5 đội không deploy được
```
1. Giải thích từng thất bại. 2. Vì sao credential không giải mã được, thiếu file gì? 3. Quy trình nâng cấp đúng. 4. Thiết kế sao lưu/khôi phục với mục tiêu: có lại trong 1 giờ, mất không quá 24 giờ dữ liệu. 5. Trong lúc Jenkins chết, làm sao vẫn deploy được bản vá khẩn?
- [ ] Có lịch diễn tập khôi phục.

## 🏆 Challenge
Viết unit test cho shared library bằng JenkinsPipelineUnit.

---
➡️ Đáp án: [solutions.md](./solutions.md)
