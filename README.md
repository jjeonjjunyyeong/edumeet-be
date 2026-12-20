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

## 리팩토링

- 0단계 기준선: 설정 파일 커밋, Flyway 스키마 고정, 코드 포맷 통일, CI ([변경 내역](https://github.com/jjeonjjunyyeong/edumeet-be/compare/baseline...stage-0))
- 1단계 테스트 안전망: MySQL 컨테이너 위 통합 테스트, 실제 JWT 요청, 결함 재현 테스트를 이슈 번호와 함께 꺼 둠 ([변경 내역](https://github.com/jjeonjjunyyeong/edumeet-be/compare/stage-0...stage-1))
