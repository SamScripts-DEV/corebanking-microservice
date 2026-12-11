snap() {
  local label="${1:?usage: snap <label>}"
  local output="load-tests/results/${ROUND:-adhoc}-snap.txt"
  local service container
  {
    echo "### ${label} $(date -Iseconds)"
    echo "host loadavg $(cut -d ' ' -f 1-3 /proc/loadavg)"
    for service in customer-service account-service; do
      container="$(docker compose ps -q "${service}")"
      [[ -n "${container}" ]] || { echo "snap: ${service} not running" >&2; return 1; }
      echo "${service} $(grep -E '^(nr_periods|nr_throttled|throttled_usec) ' \
        "/sys/fs/cgroup/system.slice/docker-${container}.scope/cpu.stat" | tr '\n' ' ')"
    done
    curl -fsS http://localhost:8082/actuator/prometheus \
      | grep -E '^hikaricp_connections_(acquire_seconds_(sum|count)|timeout_total)'
  } | tee -a "${output}"
}
