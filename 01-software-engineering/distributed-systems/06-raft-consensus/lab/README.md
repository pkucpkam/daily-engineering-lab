# DIST-06 · Lab — etcd 3 node

> **Mục tiêu:** đo thời gian mất ghi khi leader chết, thấy cụm dừng khi mất đa số.
> **Thời lượng:** 60 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.** Cần Docker.

## 1. Dựng
```yaml
name: raft
x-etcd: &etcd
  image: quay.io/coreos/etcd:v3.5.15
services:
  e1:
    <<: *etcd
    command: etcd --name e1 --listen-client-urls http://0.0.0.0:2379 --advertise-client-urls http://e1:2379 --listen-peer-urls http://0.0.0.0:2380 --initial-advertise-peer-urls http://e1:2380 --initial-cluster e1=http://e1:2380,e2=http://e2:2380,e3=http://e3:2380 --initial-cluster-state new
  e2:
    <<: *etcd
    command: etcd --name e2 --listen-client-urls http://0.0.0.0:2379 --advertise-client-urls http://e2:2379 --listen-peer-urls http://0.0.0.0:2380 --initial-advertise-peer-urls http://e2:2380 --initial-cluster e1=http://e1:2380,e2=http://e2:2380,e3=http://e3:2380 --initial-cluster-state new
  e3:
    <<: *etcd
    command: etcd --name e3 --listen-client-urls http://0.0.0.0:2379 --advertise-client-urls http://e3:2379 --listen-peer-urls http://0.0.0.0:2380 --initial-advertise-peer-urls http://e3:2380 --initial-cluster e1=http://e1:2380,e2=http://e2:2380,e3=http://e3:2380 --initial-cluster-state new
```
```bash
docker compose up -d
ctl() { docker compose exec -T "$1" etcdctl --endpoints=http://e1:2379,http://e2:2379,http://e3:2379 "${@:2}"; }
ctl e1 endpoint status -w table          # cột IS LEADER, RAFT TERM, RAFT INDEX
```

## 2. Đo gián đoạn
Terminal A, chạy trên một node *không phải* leader (ví dụ e2):
```bash
i=0; while true; do i=$((i+1)); s=$(date +%s%3N)
  docker compose exec -T e2 etcdctl --command-timeout=1s put k $i >/dev/null 2>&1 && r=ok || r=LỖI
  echo "$i $r $(( $(date +%s%3N) - s ))ms"; sleep 0.1; done
```
(e2 trỏ vào chính nó; nó chuyển tiếp cho leader.) Mỗi lần gọi mất thêm thời gian `docker exec`, nên chỉ xem số *lần lỗi liên tiếp*.

Dự đoán, rồi `docker compose kill e1` (nếu e1 là leader).

| Sự kiện | Dự đoán | Thời gian mất ghi | Term trước → sau |
| :--- | :--- | ---: | :--- |
| giết một follower | | | |
| giết leader | | | |
| giết thêm một node (còn 1/3) | | | |
| bật lại một node | | | |

## 3. Khi chỉ còn 1/3
```bash
docker compose exec e2 etcdctl get k                    # linearizable: ?
docker compose exec e2 etcdctl get k --consistency=s    # serializable: ?
```
Lệnh nào trả lời? Lệnh nào có thể trả bản cũ? Khi nào bạn chấp nhận lệnh thứ hai?

## 4. Partition thay cho kill
Bật lại đủ 3. `docker network disconnect raft_default <container leader>`. Trong container đó thử `put` và `get --consistency=s`. Nối lại, xem `endpoint status`: node cũ có tự hạ không, term là bao nhiêu?

## 5. Dọn dẹp
`docker compose down -v`

## 6. Khi gặp lỗi
- `member … has already been bootstrapped`: container cũ còn dữ liệu; `down -v` rồi `up`.
- Git Bash không có `date +%s%3N` đúng: dùng WSL.
