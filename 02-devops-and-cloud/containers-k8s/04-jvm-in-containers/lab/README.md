# CTR-04 · Lab — Chết vì native memory

> **Mục tiêu:** cùng một chương trình, hai kiểu chết; rồi dùng NMT tìm thủ phạm.
> **Thời lượng:** 90 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.** Cần Docker (Linux container).

## 1. JVM thấy gì?
```bash
for args in "--memory=1g --cpus=0.5" "--memory=4g --cpus=2" "--memory=1g --cpus=2"; do
  echo "== $args"
  docker run --rm $args eclipse-temurin:21 java -XX:+PrintFlagsFinal -version 2>/dev/null \
    | grep -E "MaxHeapSize|UseSerialGC|UseG1GC|ActiveProcessorCount"
done
```
Dự đoán từng dòng trước khi chạy.

## 2. Chương trình
`Native.java`:
```java
import java.nio.ByteBuffer;
import java.util.*;

public class Native {
    public static void main(String[] args) throws Exception {
        List<ByteBuffer> leak = new ArrayList<>();
        Runtime rt = Runtime.getRuntime();
        for (int i = 1; ; i++) {
            ByteBuffer buffer = ByteBuffer.allocateDirect(4 * 1024 * 1024);   // zero-fill nên trang nhớ được chạm thật
            leak.add(buffer);
            System.out.printf("direct=%d MB heapUsed=%d MB heapMax=%d MB%n",
                    i * 4L, (rt.totalMemory() - rt.freeMemory()) >> 20, rt.maxMemory() >> 20);
            Thread.sleep(500);
        }
    }
}
```

## 3. Hai kiểu chết
```bash
docker run --name a --memory=300m --memory-swap=300m -v "$PWD:/w" -w /w eclipse-temurin:21 java -Xmx250m Native.java
docker inspect -f '{{.State.OOMKilled}} {{.State.ExitCode}}' a
docker run --name b --memory=300m --memory-swap=300m -v "$PWD:/w" -w /w eclipse-temurin:21 java -Xmx120m -XX:MaxDirectMemorySize=60m Native.java
docker inspect -f '{{.State.OOMKilled}} {{.State.ExitCode}}' b
```
| | a | b |
| :--- | :--- | :--- |
| Dòng cuối trong log | | |
| `heapUsed` lúc chết | | |
| OOMKilled / exit code | | |
| Biết được dòng code gây lỗi? | | |

**Kỳ vọng:** `a` bị giết im lặng với heap gần như trống; `b` ném `OutOfMemoryError` kèm số dòng.

## 4. NMT
Chạy lại `a` với `--memory=1g -d` và cờ `-XX:NativeMemoryTracking=summary`:
```bash
docker exec a2 jcmd 1 VM.native_memory baseline
sleep 60
docker exec a2 jcmd 1 VM.native_memory summary.diff
```
Vùng nào có dấu `+` lớn nhất? Tính MB/phút, dự đoán giờ chết, rồi chờ xem.

Biến thể: thay vòng lặp bằng tạo 5 thread mỗi giây ngủ mãi mãi. Vùng nào tăng? Khác gì khi mỗi thread đệ quy sâu trước khi ngủ?

## 5. Dọn dẹp
`docker rm -f a b a2`

## 6. Khi gặp lỗi
- `a` không chết: thiếu `--memory-swap` bằng `--memory` nên đang dùng swap.
- Chạy `java Native.java` tốn thêm bộ nhớ cho trình biên dịch: với limit thấp, hãy `javac` trước.
- Git Bash trên Windows đổi `/w` thành đường dẫn Windows: đặt `MSYS_NO_PATHCONV=1`.
