#!/bin/bash
# MariaDB 컨테이너가 "처음 만들어질 때" 한 번만 실행된다(DB 볼륨이 비어 있을 때).
# 이미 만들어진 DB에는 다시 실행되지 않는다. 바꿨다면: docker compose down -v 로 DB를 지우고 다시 띄운다.
#
# 계정 2개를 나눠 쓴다.
#   medicode_admin : 테이블을 만들고 바꾸는 계정. Flyway(마이그레이션)만 쓴다. (컨테이너가 MARIADB_USER 로 자동 생성)
#   medicode_app   : 앱이 평소에 쓰는 계정. 데이터 읽기·추가·수정·삭제만 된다. 테이블 생성·삭제·비우기는 안 된다.
set -euo pipefail

if [ -z "${DB_APP_PASSWORD:-}" ]; then
  echo "DB_APP_PASSWORD 가 비어 있습니다. .env 를 확인하세요." >&2
  exit 1
fi

mariadb --protocol=socket -uroot -p"${MARIADB_ROOT_PASSWORD}" <<SQL
CREATE USER IF NOT EXISTS 'medicode_app'@'%' IDENTIFIED BY '${DB_APP_PASSWORD}';
GRANT SELECT, INSERT, UPDATE, DELETE ON \`${MARIADB_DATABASE}\`.* TO 'medicode_app'@'%';
FLUSH PRIVILEGES;
SQL

echo "medicode_app 계정 생성 완료(데이터 읽기·쓰기만 허용)"
