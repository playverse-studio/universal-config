# Universal Config

모드 설정을 한곳에 보관하고, 창 하나에서 바꾸는 Fabric 모드 (Minecraft 1.21.1)

![설정 창](docs/screenshot.png)

- 모든 설정이 `config/universal/`에 모입니다.
- 설정 창은 자동으로 만들어집니다. 모드는 항목만 적으면 됩니다.
- 서버 설정은 관리자가 게임 안에서 바꿀 수 있고, 다시 시작하지 않아도 적용됩니다.

Fabric Language Kotlin이 필요합니다. 설정 창을 쓰려면 클라이언트에 [Universal Window](https://github.com/playverse-studio/universal-window) 1.3.0 이상도 있어야 합니다. 서버에는 필요 없습니다.

## 설정 창

아래 방법으로 엽니다.

- 마인크래프트 `설정` 화면 오른쪽 위의 `모드 설정`
- `/configs` 또는 `/설정`
- 조작 설정에서 정한 키 (처음에는 비어 있음)

바꾸면 바로 저장됩니다. `내 설정`은 내 컴퓨터에, `서버 설정`은 서버에 저장됩니다. 서버 설정은 관리자(권한 레벨 2)와 싱글플레이 월드의 주인만 바꿀 수 있습니다. 월드 밖에서 바꾼 서버 설정은 싱글플레이에 적용됩니다.

## 명령어

콘솔처럼 창을 쓸 수 없는 곳에서는 명령어로 서버 설정을 바꿉니다. 모두 관리자 전용입니다.

| 명령어 | 설명 |
|---|---|
| `/configs get <모드> [항목]` | 값 보기 |
| `/configs set <모드> <항목> <값>` | 값 바꾸기 |
| `/configs reset <모드> <항목>` | 기본값으로 되돌리기 |
| `/configs reload` | 직접 고친 파일 다시 읽기 |

## 파일

`config/universal/<모드>-client.json`과 `<모드>-server.json`에 저장됩니다.

- 값이 잘못됐으면 그 항목만 기본값을 씁니다.
- JSON이 깨졌으면 `.broken`을 붙여 남겨두고 새로 만듭니다.
- 모르는 항목은 지우지 않습니다.

## API

`Config`를 상속해 항목을 적고, 모드를 초기화할 때 한 번 불러오면 됩니다.

```kotlin
object MyConfig : Config("my_mod", ConfigSide.SERVER) {
    var isEnabled by toggle("game.enabled", true)
    val lives by number("game.lives", 3, 1, 10)
    val mode by choice("game.mode", Mode.EASY)
}

override fun onInitialize() {
    MyConfig
}
```

값은 `MyConfig.lives`처럼 읽습니다. `var`로 만든 항목에 값을 넣으면 파일에도 저장됩니다. 바뀔 때 할 일이 있으면 `by` 대신 `=`로 만들고 `onChange`를 쓰세요.

```kotlin
val lives = number("game.lives", 3, 1, 10)

lives.onChange { println("목숨: $it") }
lives.value = 5
```

Java에서는 이렇게 씁니다.

```java
private static final Config CONFIG = new Config("my_mod", ConfigSide.SERVER);
public static final Option<Boolean> ENABLED = CONFIG.toggle("game.enabled", true);
```

### 항목 종류

| 메서드 | 값 | 창에 보이는 모양 |
|---|---|---|
| `toggle(키, 기본값)` | `Boolean` | 스위치 |
| `number(키, 기본값, 최소, 최대, 간격)` | `Int` | 슬라이더. 100칸이 넘으면 입력칸 |
| `decimal(키, 기본값, 최소, 최대, 간격)` | `Double` | 위와 같음 |
| `text(키, 기본값, 최대 길이)` | `String` | 입력칸 |
| `choice(키, 기본값)` | enum | 콤보 박스 |
| `color(키, 기본값)` | `Int` (`0xRRGGBB`) | 색 선택창 |
| `item(키, 기본값, 종류)` | `ResourceLocation` | 아이템 선택창. 종류는 `#minecraft:logs` 같은 태그 |

키를 `game.lives`처럼 쓰면 `game` 묶음 안에 들어갑니다.

### 이름 붙이기

언어 파일에 적습니다. 없으면 키가 그대로 보입니다.

```json
{
  "config.my_mod.title": "내 모드",
  "config.my_mod.game": "게임",
  "config.my_mod.game.lives": "목숨",
  "config.my_mod.game.lives.description": "이 줄은 이름 아래에 작게 나옵니다.",
  "config.my_mod.game.mode.easy": "쉬움"
}
```

### 창 열기

클라이언트에서 `ConfigScreen.open("my_mod")`를 부르면 그 모드의 설정이 열립니다.

### 의존성 추가

`build.gradle.kts`

```kotlin
repositories {
	maven("https://jitpack.io")
}

dependencies {
	modImplementation("com.github.playverse-studio:universal-config:1.0.0")
}
```

`fabric.mod.json`

```json
"depends": { "universal_config": "*" }
```

## 빌드

관련 모드가 옆 폴더에 있으면 그 소스를 쓰고, 없으면 JitPack 등에서 받습니다.

```
./gradlew build
```
