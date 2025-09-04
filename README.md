# 게임 채팅 번역기
[![Download](https://img.shields.io/badge/Download-Download%20releases-brightgreen.svg)](https://github.com/Zandura1212/ValorantChattingTranslator/releases)

## ℹ️ 정보

발로란트 중국서버를 하다가 채팅을 못 알아먹겠어서 만들었습니다.  
채팅 인식률은 그다지 좋지 않지만 그래도 쓸만은 합니다.

### 현재 지원하는 언어는 영어, 한국어, 중국어(간체), 중국어(번체), 일본어 입니다.

이 프로그램은 Java로 만들어졌으며, [JDK 21](https://www.oracle.com/java/technologies/javase/jdk21-archive-downloads.html)이 필요합니다.  
또한 이 프로그램은 [Tesseract OCR](https://github.com/tesseract-ocr/tesseract)을 사용하여 문자를 인식하였습니다.

나중에는 다른 게임도 인식할 수 있도록, 채팅 인식률을 더 높일 수 있도록 업데이트 할 예정입니다.

개발을 잘은 못하지만 열심히 해보았습니다 😊

## 📝 사용방법

[JDK 21](https://www.oracle.com/java/technologies/javase/jdk21-archive-downloads.html)를 설치합니다.

[여기](https://github.com/Zandura1212/ValorantChattingTranslator/releases)서 최신 버전의 .jar 파일을 설치합니다.

[Google App Script](https://script.google.com/) 에서 새 프로젝트 버튼을 누른 후, 아래 코드를 입력합니다
```
function doGet(e) {
  
  var text = e.parameter.text;
  var source = e.parameter.source !== undefined ? e.parameter.source : "";
  var target = e.parameter.target !== undefined ? e.parameter.target : "en";
  var translated = LanguageApp.translate(text, source, target);
  return ContentService.createTextOutput(translated).setMimeType(ContentService.MimeType.TEXT);

}
```

이후, 우측 상단의 배포 버튼을 클릭 - 웹 앱 선택 - 엑세스 권한이 있는 사용자를 *모든 사용자*로 변경합니다.

그 후 URL을 복사한 후, .jar파일을 실행하여 URL 부분에 붙여넣습니다.

그 이후 언어를 선택하고, 캡쳐 모드를 정해줍니다. (Full Screen 추천)

Start 버튼을 눌러 시작해줍니다.

## 💬 채팅 인식 방식

현재 지원하는 게임은 [발로란트](https://playvalorant.com/)밖에 없습니다.

기본 값인 400ms마다 창이 활성화 또는 전체화면을 캡쳐하여  
FHD기준으로 (30, 970) 부터 (440, 60)까지 발로란트 채팅기준으로 2줄정도를 사진을 찍습니다.

찍은 사진을 가지고 [Tesseract OCR](https://github.com/tesseract-ocr/tesseract)를 사용하여 선택된 언어로 문자를 인식합니다

OCR 인식된 문자를 [Google App Script](https://script.google.com)로 보내 번역을 하여, 표시를 합니다.
