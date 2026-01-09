#!/bin/bash
set -euo pipefail

cd ..

# pom.xml에서 현재 버전 추출
CURRENT_VERSION=$(grep -oP '(?<=<revision>)[^<]+' pom.xml | head -1)

if [ -z "$CURRENT_VERSION" ]; then
    echo "버전을 찾을 수 없습니다." >&2
    exit 1
fi

# 버전을 마이너.패치 형태로 분리 (예: 1.4.0 -> 1 4 0)
IFS='.' read -ra VERSION_PARTS <<< "$CURRENT_VERSION"
MAJOR="${VERSION_PARTS[0]}"
MINOR="${VERSION_PARTS[1]}"
PATCH="${VERSION_PARTS[2]:-0}"

# 패치 버전 증가
PATCH=$((PATCH + 1))
NEW_VERSION="${MAJOR}.${MINOR}.${PATCH}"

echo "현재 버전: ${CURRENT_VERSION}"
echo "새 버전: ${NEW_VERSION}"

# pom.xml에서 revision 값 업데이트 (Linux/Mac용)
if [[ "$OSTYPE" == "darwin"* ]]; then
    # macOS
    sed -i '' "s/<revision>${CURRENT_VERSION}<\/revision>/<revision>${NEW_VERSION}<\/revision>/" pom.xml
else
    # Linux
    sed -i "s/<revision>${CURRENT_VERSION}<\/revision>/<revision>${NEW_VERSION}<\/revision>/" pom.xml
fi

echo "버전이 ${NEW_VERSION}으로 업데이트되었습니다."

# 빌드 실행
mvn -s .mvn/settings.xml clean package -DskipTests