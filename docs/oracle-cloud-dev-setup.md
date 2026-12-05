# Oracle Cloud 무료 dev 서버 생성 따라하기

기록일: 2026-12-04

현재 상태: 설정을 입력하고 Create를 눌렀으나, 오사카 AD-1의 A1 용량 부족으로 서버 생성에 실패했다. 서버 접속과 애플리케이션 배포는 아직 진행하지 않았다. 나중에 아래 값을 다시 입력해 생성한다.

## 1. 기본 정보

Oracle Cloud 콘솔 → 컴퓨트(Compute) → 인스턴스(Instances) → 인스턴스 생성(Create instance).

| 항목 | 입력·선택 값 | 의미 |
| --- | --- | --- |
| 리전 | 일본 중앙(오사카), `ap-osaka-1` | 가입 시 선택한 홈 리전 |
| 이름 | `tiny-days-dev` | 서버 이름 |
| 구획(Compartment) | 현재 계정의 `(root)` | 리소스를 담는 관리 구역 |
| 가용성 도메인 | `AD-1` | 화면에서 선택 가능했던 서버 배치 구역 |
| Capacity type | `on-demand` | 기본값 유지 |
| Fault domain | Oracle이 최적의 도메인 선택 | 특정 도메인을 직접 지정하지 않음 |

## 2. 이미지와 모양

### 이미지 변경(Change image)

1. Ubuntu를 선택한다.
2. **Canonical Ubuntu 24.04 Minimal aarch64**를 선택한다.
3. 이미지 선택(Select image)으로 적용한다.

`aarch64`는 A1 서버에 필요한 ARM64 아키텍처다. Minimal은 기본 설치 도구가 적은 이미지다. 이미지 빌드는 재시도 시 제공되는 빌드를 사용한다.

화면에서 Ubuntu 로고와 운영체제 요약이 서로 다르게 표시된 적이 있었다. **마지막 검토 화면의 Operating system이 원하는 이미지인지 확인한다.** 처음에는 22.04가 선택되어 있었고, 마지막에 사용자가 24.04 Minimal aarch64로 수정했다고 확인했다.

### 모양 변경(Change shape)

1. Instance type: **Virtual machine**.
2. Shape series: **Ampere**.
3. **VM.Standard.A1.Flex** 선택.
4. 행 왼쪽의 작은 ▶를 펼친다.
5. 아래 값을 입력하고 **Select shape**를 눌러 적용한다.

| 항목 | 값 |
| --- | --- |
| Number of OCPUs | `2` |
| Amount of memory (GB) | `12` |
| Enable burstable performance | 꺼짐 |

마지막 검토 화면에서 **2 OCPU / 12GB**인지 다시 확인한다. AMD의 E2.1.Micro(메모리 1GB)와 혼동하지 않는다. Upgrade 버튼은 이번 무료 서버 생성 과정에서 누르지 않았다.

## 3. 보안(Security)

이번 생성 시 선택한 값:

- Shielded instance: 꺼짐.
- Advanced options: 변경하지 않음.

이는 생성 당시의 설정 기록이다. 서버·웹사이트 보안검수가 완료됐다는 뜻은 아니다. SSH 접근 제한, HTTPS, 업데이트, 관리자 접근 제한은 생성 후 별도로 적용한다.

## 4. 네트워킹(Networking)

| 항목 | 입력·선택 값 | 의미 |
| --- | --- | --- |
| VNIC name | `tiny-days-dev-vnic` | 서버의 가상 랜카드 이름 |
| Primary network | Create new virtual cloud network | 전용 가상 네트워크 생성 |
| New virtual cloud network name | `tiny-days-dev-vcn` | VCN 이름 |
| Create in compartment | 현재 계정의 `(root)` | 생성 위치 |
| Subnet | Create new public subnet | 공인 IP를 붙일 수 있는 서브넷 생성 |
| New subnet name | `tiny-days-dev-public` | 서브넷 이름 |
| Subnet CIDR block | `10.0.0.0/24` | 내부 IP 주소 범위 |
| Private IPv4 address | Automatically assign private IPv4 address | 내부 IP 자동 할당 |
| DNS record | Yes | 검토 화면에 표시된 값 |
| Network security groups | No | 이번 생성에서 별도 NSG를 선택하지 않음 |
| IPv6 | 별도로 설정하지 않음 | 이번에는 IPv4 사용 |

새 VCN을 선택하면 추가로 나타나는 VCN 주소 범위는 기본값을 유지했다. 정확한 VCN CIDR 값은 당시 화면에서 기록하지 않았다. 서브넷의 `10.0.0.0/24`가 VCN 범위에 포함되는지 확인한다.

### 공인 IP 스위치가 비활성화됐던 상황

새 public subnet과 새 VCN을 선택했지만 **Automatically assign public IPv4 address**가 비활성화되어 켤 수 없었다. 원인은 확인하지 못했다.

- 이번 검토 화면의 **Public IPv4 address는 No**였다.
- 같은 상황이면 공인 IP 없이 생성하고, 생성 후 VNIC의 사설 IP에 공인 IP를 연결하는 작업을 진행한다.
- 공인 IP 연결만으로 인터넷 접속이 완성되지는 않는다. 서브넷의 공인 IP 허용 여부, Internet Gateway와 라우팅, 보안 목록/NSG 및 서버 방화벽을 함께 확인해야 한다.
- 공인 IP와 필요한 접근 규칙을 설정하기 전에는 외부 SSH·웹 접속이 준비되지 않은 상태다.

## 5. SSH 키

안내한 방식은 **Generate a key pair for me(키 쌍 자동 생성)**다.

1. **Save private key**를 눌러 개인 키를 안전한 로컬 폴더에 저장한다.
2. 공개 키도 저장해둔다.
3. 생성 전에 개인 키 파일이 실제로 저장됐는지 확인한다. 대화에서는 저장 완료를 별도로 확인하지 못했다.

개인 키는 서버 로그인에 사용하는 열쇠다. 채팅, Git 저장소, 웹사이트에 올리지 않는다. 문서에 키 내용을 적지 않는다.

## 6. 저장소(Storage)

| 항목 | 값 |
| --- | --- |
| Specify a custom boot volume size and performance setting | 꺼짐 |
| Boot volume 크기 | 기본값 유지, 당시 화면 약 46.6GB |
| Use in-transit encryption | 켜짐 |
| Encrypt this volume with a key that you manage | 꺼짐, Oracle 관리 키 사용 |
| Block volumes | 추가하지 않음 |

Boot volume은 운영체제와 프로그램을 저장하는 디스크다. In-transit encryption은 서버와 디스크 사이 통신을 암호화한다.

## 7. 검토와 무료 범위 확인

Create 전에 아래를 확인한다.

- [ ] 이름: `tiny-days-dev`.
- [ ] 이미지: **Canonical Ubuntu 24.04 Minimal aarch64**.
- [ ] 모양: **VM.Standard.A1.Flex, 2 OCPU, 12GB**.
- [ ] SSH 개인 키 저장 완료.
- [ ] 오사카가 홈 리전인지 확인. 이번 계정은 사용자 확인 완료.
- [ ] 기존 부팅·블록 디스크와 합쳐 무료 저장소 한도 이내인지 확인. 이번에는 첫 서버였다.
- [ ] 공인 IP 유무 확인. 이번에는 `No`였으며 생성 후 연결이 필요하다.
- [ ] View estimated cost에서 예상 비용 확인.

당시 예상 비용은 **Boot volume $2.76/month, 합계 $2.76/month**로 표시됐다. 이 숫자만으로 실제 과금 여부를 확정하지 않는다. 무료 적용 조건과 계정 전체 사용량을 함께 확인한다.

2026-12-04에 확인한 Oracle 공식 문서 기준:

- A1 무료 할당: 월 **1,500 OCPU시간 / 9,000GB시간**, Always Free 계정에서 **2 OCPU / 12GB**에 해당.
- 홈 리전의 부팅·블록 볼륨 합계 **200GB** 무료.
- 무료 리소스라도 생성 가능한 용량이 부족할 수 있다.
- 유휴 Always Free 인스턴스는 회수될 수 있으므로 DB 백업은 서버 외부에도 보관할 계획이다.

무료 조건은 변경될 수 있다. 나중에 재시도할 때 공식 문서와 콘솔의 Always Free 표시, 계정 사용량을 다시 확인한다. 생성 후 부팅 볼륨의 무료 적용 표시와 비용 분석도 확인한다.

## 8. 실제 생성 결과와 재시도

Create를 눌렀을 때 다음 API Error가 발생했다.

```text
Out of capacity for shape VM.Standard.A1.Flex in availability domain AD-1.
```

오사카 AD-1에 요청한 A1 서버를 배치할 용량이 없다는 의미다. 당시 서버 생성은 실패했으며, 확보 시점은 알 수 없다.

재시도 방법:

1. 인스턴스 목록에서 이미 생성된 서버가 있는지 먼저 확인한다.
2. 필요하면 위 설정을 다시 입력한다. 생성 실패 후 네트워크 등 일부 리소스가 남아 있는지도 확인하고, 같은 이름의 기존 리소스를 사용할지 판단한다.
3. Fault domain은 Oracle 자동 선택으로 유지한다.
4. 무료 조건과 사양을 다시 확인한 뒤 Create를 재시도한다.
5. 같은 Out of capacity 오류면 시간을 두고 재시도한다. 이번 오사카 화면에서는 AD-1만 선택 가능했다.

홈 리전 밖으로 바꾸거나 유료 모양으로 변경하는 것은 이번 계획에 포함되지 않는다. 유료 계정 전환도 서버 확보를 보장하지 않으므로, 이 문서를 따라 하면서 임의로 Upgrade하지 않는다.

## 9. 생성 성공 후 이어서 할 일

아래는 아직 수행하지 않은 작업이다.

1. 인스턴스 Running 상태, 선택 이미지·사양, 부팅 볼륨 무료 적용 여부 확인.
2. 공인 IP 연결과 Internet Gateway/라우팅 확인.
3. SSH(22)는 본인 공인 IP(`/32`)로 제한. DB와 Spring Boot 내부 포트는 인터넷에 직접 공개하지 않기.
4. SSH 키로 접속하고 운영체제 업데이트.
5. Java 21, 현재 프로젝트에 맞는 DB, Nginx 구성.
6. dev 도메인과 HTTPS 구성, 관리자 접근 제한.
7. 비밀 설정을 서버에 별도 보관하고 백엔드 배포.
8. EXE를 dev API 주소로 다시 빌드하고 다운로드 연결. 기존 EXE는 `localhost:8080/api/client`를 바라보는 빌드다.
9. 외부 DB 백업과 복구 확인, 베타 테스트 및 운영 배포 전 보안검수 진행.

관련 검수 문서: [보안검수 가이드](security-review-guide.md).

## 공식 참고 자료

- [Always Free 리소스와 용량 부족 안내](https://docs.oracle.com/en-us/iaas/Content/FreeTier/freetier_topic-Always_Free_Resources.htm)
- [비용 추정 안내](https://docs.oracle.com/en-us/iaas/Content/Billing/Tasks/signingup_topic-Estimating_Costs.htm)
- [Oracle Cloud Free Tier FAQ](https://www.oracle.com/cloud/free/faq/)
