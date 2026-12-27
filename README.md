# EduMeet 백엔드

청각장애 학습자를 위한 화상 강의 서비스

`baseline` 태그까지 팀 작업, 이후 커밋은 개인 리팩토링. 팀 프로젝트 당시 내용은 [baseline 태그의 README](https://github.com/jjeonjjunyyeong/edumeet-be/blob/baseline/README.md) 참고.

## 기술 스택

- Java 17, Spring Boot 3.5, Gradle
- MySQL 8.0, Spring Data JPA, QueryDSL, Flyway
- Spring Security, JWT, Kakao OAuth2
- Redis, Spring Mail
- AWS S3, LiveKit
- GitHub Actions, Docker Compose

## 구현 범위

### 회원
- 회원가입, 로그인, 로그아웃
- JWT 액세스·리프레시 토큰 발급, 액세스 토큰 재발급
- 카카오 OAuth2 로그인
- 이메일 인증 코드 발송과 검증 (Redis, 3분 만료)
- 이메일 중복 확인, 회원 검색

### 클래스
- 클래스 개설, 조회, 삭제
- 학생 초대, 초대 수락과 거절
- 멤버 조회, 강퇴
- 클래스 썸네일 업로드

### 게시판
- 클래스별 계층형 카테고리 (생성, 수정, 이동, 활성화)
- 게시글 작성, 조회, 수정, 삭제와 복구
- 좋아요, 싫어요, 카테고리별 기준값에 따른 추천 게시글 지정
- 댓글과 대댓글

### 과제
- 과제 출제, 조회, 삭제와 복구
- 과제 제출, 학생별 제출 현황 조회

### 화상 강의
- LiveKit 입장 토큰 발급, 강의 종료
- 클래스별 강의 목록, 방 정보 조회
- 강의 요약본(Markdown, PDF) 수신과 S3 저장, 다운로드 (STT와 요약은 별도 Python 서비스)

### 파일
- 첨부 파일 S3 업로드, 조회, 삭제
- 이미지 썸네일 생성
- 업로드용 Presigned URL 발급

## 로컬 실행

Docker, JDK 17 필요.

```bash
docker compose -f perf/compose.yml up -d mysql redis
./gradlew bootRun --args='--spring.profiles.active=local'
```

`local` 프로필은 위 MySQL·Redis에 연결하고, 외부 서비스(메일, 카카오, S3, LiveKit)는 가짜 값을 씀. 메일 발송, 카카오 로그인, 파일 업로드는 동작하지 않음.

앱까지 컨테이너로 띄울 때는 `docker compose -f perf/compose.yml up -d --build`. 앱은 `prod` 프로필로 18080 포트에 뜨고, 측정용 자원 제한(앱 CPU 2·메모리 1GB, MySQL CPU 2·메모리 2GB)이 걸림.

### 측정

[k6](https://k6.io) 필요. Windows에서는 Git Bash로 실행.

```bash
./perf/seed.sh        # 시드 데이터를 만들고 perf/dump에 덤프 저장
./perf/measure.sh     # 덤프를 복원해 가며 전체 시나리오 측정. ./perf/measure.sh 2a 4c처럼 골라서도 가능
./perf/restore.sh && ./gradlew queryCount    # 요청당 쿼리 수
```

앱과 k6를 다른 서버에 두고 잴 때는 k6 서버에서 실행. 앱 서버에는 Docker, k6 서버에는 Docker CLI와 k6가 필요하고, k6 서버에서 앱 서버로 SSH 키 접속이 돼야 함. 시드 덤프는 로컬에서 만들어 k6 서버의 `perf/dump`에 복사.

```bash
export DOCKER_HOST=ssh://<사용자>@<앱 서버>
export BASE_URL=http://<앱 서버>:18080
./perf/measure.sh
```

측정 결과는 `perf/result`에 저장됨. 스크립트는 측정용 컨테이너와 볼륨을 지우고 다시 만듦.

## 리팩토링

- 0단계 기준선: 설정 파일 커밋, Flyway 스키마 고정, 코드 포맷 통일, CI ([변경 내역](https://github.com/jjeonjjunyyeong/edumeet-be/compare/baseline...stage-0))
- 1단계 테스트 안전망: MySQL 컨테이너 위 통합 테스트, 실제 JWT 요청, 결함 재현 테스트를 이슈 번호와 함께 꺼 둠 ([변경 내역](https://github.com/jjeonjjunyyeong/edumeet-be/compare/stage-0...stage-1))
- 1.5단계 기준 측정: 시드 데이터와 k6 시나리오로 변경 전 응답 시간·처리량·쿼리 수를 기록 ([변경 내역](https://github.com/jjeonjjunyyeong/edumeet-be/compare/stage-1...stage-1.5), [측정 결과](https://github.com/jjeonjjunyyeong/edumeet-be/issues/88#issuecomment-8114567172))
