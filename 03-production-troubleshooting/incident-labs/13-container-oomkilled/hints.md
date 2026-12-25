# INC-13 · Gợi ý điều tra

<details><summary>🔍 Hint 1 — Nhìn vào đâu?</summary>

Trong NMT, nhìn `committed`, không nhìn `reserved`. Sắp giảm dần. `Other` là gì? (Với JDK 11+, thường là direct `ByteBuffer`.) `thread #` là bao nhiêu?
</details>

<details><summary>🛠️ Hint 2 — Hỏi câu gì?</summary>

100 khách → 401 thread, `Other` khoảng 200 MB. Chia mỗi số cho 100. Mỗi khách để lại những gì? Các thread đang *làm gì* trong thread dump?
</details>

<details><summary>🎯 Hint 3 — Gần đáp án</summary>

`sessions` là Map chỉ có `computeIfAbsent`. Khi nào một `ExportSession` bị bỏ ra? Trên heap nó nhỏ cỡ nào, và nó giữ gì *ngoài* heap?
</details>
