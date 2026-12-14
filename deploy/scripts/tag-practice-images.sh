# 仅用于把测试机已有的 centos7:ssh 镜像打上练习节点 Tag。
# 这不是平台运行的必要步骤；实际镜像可能不同，请按真实镜像配置。
set -e
if ! docker image inspect centos7:ssh >/dev/null 2>&1; then
  echo "centos7:ssh 不存在，跳过"
  exit 0
fi
for name in master slave1 slave2; do
  docker tag centos7:ssh "${name}:latest"
  echo "tagged centos7:ssh -> ${name}:latest"
done
docker images | grep -E '^(master|slave1|slave2)'
