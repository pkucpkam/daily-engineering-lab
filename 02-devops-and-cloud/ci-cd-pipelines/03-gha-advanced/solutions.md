# CICD-03 · Đáp án — GitHub Actions nâng cao

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) composite. (b) reusable. (c) reusable: cần `environment`, thứ composite không có. (d) composite.
</details>

### E2
<details><summary>Xem đáp án</summary>

8 − 2 (windows+16 với hai bản java) = **6 job**. Mỗi job 1,5 → 2 phút: 12 phút. Windows có hệ số nhân phút ở gói tính theo phút: hóa đơn cao hơn số này.
</details>

### E3
<details><summary>Xem đáp án</summary>

Lượt 1 chạy xong; lượt 2 đang chờ bị lượt 3 thay; lượt 3 chạy. Kết quả cuối là commit mới nhất. Ai kỳ vọng "mọi commit đều được deploy" sẽ ngạc nhiên.
</details>

### E4
<details><summary>Xem đáp án</summary>

4 + 7 + 2 = **13 phút**. Bỏ lint: vẫn 13. Chia `it` làm hai (3,5): đường găng 4 + max(3; 3,5) + 2 = **9,5 phút**, chưa kể khởi động. Chia tiếp cũng không dưới 9 vì `unit` 3 phút.
</details>

### E5
<details><summary>Xem đáp án</summary>

Lỗi hay gặp: quên `permissions` ở bên gọi nên job con bị 403 khi đẩy image.
</details>

### E6
<details><summary>Xem đáp án</summary>

Tự chấm: thay đổi nào *không* có tác dụng cũng ghi vào. Một lần chạy không đủ, runner dao động 10–20%.
</details>

### E7
<details><summary>Xem đáp án</summary>

```yaml
ci-ok:
  if: always()
  needs: [build, integration]
  runs-on: ubuntu-24.04
  steps:
    - run: |
        echo '${{ toJSON(needs) }}' | jq -e 'all(.[]; .result == "success" or .result == "skipped")'
```
Thiếu `always()` thì khi job trước đỏ, `ci-ok` bị *bỏ qua*, và GitHub coi "bỏ qua" là đạt: cổng mở đúng lúc cần đóng.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Group chứa SHA nên mỗi commit một nhóm: không có gì để tranh.
2. `group: deploy-production`. Job chờ duyệt giữ chỗ trong nhóm hay không là chi tiết nền tảng: thử trên repo của bạn; dù thế nào, đừng dựa riêng vào nó.
3. Trước khi deploy, kiểm tra bản đang chạy có phải *tổ tiên* của bản này:
```bash
current=$(curl -fs https://orders.example.com/actuator/info | jq -r .git.commit.id)
git fetch --unshallow 2>/dev/null || true
git merge-base --is-ancestor "$current" "$GITHUB_SHA" || { echo "Từ chối: production mới hơn $GITHUB_SHA"; exit 1; }
```
4. Lùi bản là một *workflow riêng* có input và lý do, bỏ qua chốt một cách tường minh. Hoặc `git revert` để lịch sử luôn tiến.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Job và step; runner riêng và chung; có `environment`/secrets và không.
2. Chuỗi phụ thuộc dài nhất; nó quyết định thời gian tổng.
3. Trạng thái nửa vời khó phục hồi hơn chờ vài phút.
4. Tag bị trỏ sang mã độc.
5. Khởi động mỗi job và mảnh chậm nhất là phần không chia được.
</details>
