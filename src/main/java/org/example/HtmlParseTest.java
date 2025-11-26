package org.example;

import org.docx4j.convert.in.xhtml.FormattingOption;
import org.docx4j.convert.in.xhtml.XHTMLImporterImpl;
import org.docx4j.jaxb.Context;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.openpackaging.parts.WordprocessingML.NumberingDefinitionsPart;
import org.docx4j.wml.*;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class HtmlParseTest {

    /**
     * [Core] CSS 파서 및 인라이너
     */
    public static void applyCssToHtml(Document doc, String cssContent) {
        if (cssContent == null || cssContent.trim().isEmpty()) return;

        // 1. CSS 주석 제거
        String cleanCss = cssContent.replaceAll("/\\*[\\s\\S]*?\\*/", "");

        // 2. CSS 규칙 파싱
        Pattern pattern = Pattern.compile("([^{]+)\\{([^}]+)\\}");
        Matcher matcher = pattern.matcher(cleanCss);

        while (matcher.find()) {
            String selectorGroup = matcher.group(1).trim();
            String properties = matcher.group(2).trim();

            String[] selectors = selectorGroup.split(",");

            for (String selector : selectors) {
                selector = selector.trim();
                try {
                    Elements elements = doc.select(selector);
                    for (Element el : elements) {
                        String currentStyle = el.attr("style");
                        // 기존 스타일에 덧붙임 (뒤에 오는 것이 우선순위 높음)
                        String newStyle = currentStyle.isEmpty()
                                ? properties
                                : currentStyle + "; " + properties;
                        el.attr("style", newStyle);
                    }
                } catch (Exception e) {
                    // 복잡한 선택자는 무시
                }
            }
        }
    }

    /**
     * [Pre-process] HTML 구조 보정 및 스타일 적용
     */
    public static String preProcessQuillHtml(String html, String combinedCss) {
        Document doc = Jsoup.parse(html);

        // 1. 구조 정리
        doc.select("temporary").remove();
//        for (Element customTag : doc.select("custom-tag")) {
//            customTag.tagName("span");
//        }

        // 2. 리스트 구조 복구
        for (Element ol : doc.select("ol")) {
            if (!ol.attr("style").contains("list-style-type")) {
                ol.attr("style", ol.attr("style") + "; list-style-type: decimal; margin-left: 20px;");
            }
        }
        for (Element ul : doc.select("ul")) {
            if (!ul.attr("style").contains("list-style-type")) {
                ul.attr("style", ul.attr("style") + "; list-style-type: disc; margin-left: 20px;");
            }
        }

        // 3. 테이블 기본 설정
        for (Element table : doc.select("table")) {
            if (!table.attr("style").contains("border-collapse")) {
                table.attr("style", table.attr("style") + "; border-collapse: collapse;");
            }
        }

        // 4. [중요] 합쳐진 CSS 문자열 적용
        applyCssToHtml(doc, combinedCss);

        // 5. 내부 <style> 태그 적용
        for (Element styleTag : doc.select("style")) {
            applyCssToHtml(doc, styleTag.html());
        }

        // 6. 안전장치 (Quill 클래스 매핑)
        mapClassToStyle(doc, ".ql-align-center", "text-align", "center");
        mapClassToStyle(doc, ".ql-align-right", "text-align", "right");
        mapClassToStyle(doc, ".ql-indent-1", "margin-left", "30px");
        mapClassToStyle(doc, ".ql-indent-2", "margin-left", "60px");

        doc.outputSettings().syntax(Document.OutputSettings.Syntax.xml);
        return doc.html();
    }

    private static void mapClassToStyle(Document doc, String selector, String property, String value) {
        for (Element el : doc.select(selector)) {
            String current = el.attr("style");
            if (!current.contains(property)) {
                el.attr("style", current + "; " + property + ": " + value + ";");
            }
        }
    }

    /**
     * [Helper] 여러 CSS 파일을 읽어서 하나의 문자열로 합침
     */
    private static String combineCssFiles(List<String> cssPaths) {
        StringBuilder sb = new StringBuilder();
        for (String path : cssPaths) {
            try {
                File file = new File(path);
                if (file.exists()) {
                    String content = new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8);
                    sb.append("\n/* Source: ").append(file.getName()).append(" */\n");
                    sb.append(content).append("\n");
                    System.out.println("CSS 로드됨: " + path);
                } else {
                    System.err.println("경고: CSS 파일을 찾을 수 없음 - " + path);
                }
            } catch (IOException e) {
                System.err.println("에러: CSS 읽기 실패 - " + path);
            }
        }
        return sb.toString();
    }

    /**
     * [Helper] 디렉토리 내의 모든 .css 파일을 찾아서 경로 리스트 반환
     */
    private static List<String> getCssFilesInDirectory(String dirPath) {
        List<String> cssFiles = new ArrayList<>();
        File dir = new File(dirPath);
        if (dir.exists() && dir.isDirectory()) {
            File[] files = dir.listFiles((d, name) -> name.toLowerCase().endsWith(".css"));
            if (files != null) {
                // 이름순 정렬 (순서 보장을 위해 필수)
                Arrays.sort(files, Comparator.comparing(File::getName));
                for (File f : files) {
                    cssFiles.add(f.getAbsolutePath());
                }
            }
        }
        return cssFiles;
    }

    /**
     * [Main Convert] List<String>으로 CSS 경로들을 받음
     */
    public static void convert(String htmlPath, List<String> cssPaths, String outputPath) throws Exception {
        String html = new String(Files.readAllBytes(Paths.get(htmlPath)), StandardCharsets.UTF_8);

        // 여러 CSS 파일을 하나로 합침
        String combinedCss = combineCssFiles(cssPaths);

        String[] htmlSections = html.split("<custom-tag\\s+class=['\"]page-break['\"]\\s*>\\s*</custom-tag>");

        WordprocessingMLPackage wordPackage = WordprocessingMLPackage.createPackage();
        NumberingDefinitionsPart ndp = new NumberingDefinitionsPart();
        wordPackage.getMainDocumentPart().addTargetPart(ndp);
        ndp.unmarshalDefaultNumbering();

        // 각 섹션을 순회하며 변환
        int lastContentCount = 0;
        for (int i = 0; i < htmlSections.length; i++) {
            String section = htmlSections[i].trim();

            // 빈 섹션은 건너뛰기
            if (section.isEmpty()) {
                continue;
            }

            // 각 섹션 전처리 및 변환
            String processedHtml = preProcessQuillHtml(section, combinedCss);

            XHTMLImporterImpl importer = new XHTMLImporterImpl(wordPackage);
            importer.setParagraphFormatting(FormattingOption.CLASS_PLUS_OTHER);
            importer.setRunFormatting(FormattingOption.CLASS_PLUS_OTHER);
            importer.setTableFormatting(FormattingOption.CLASS_PLUS_OTHER);

            List<Object> convertedContent = importer.convert(processedHtml, null);
            wordPackage.getMainDocumentPart().getContent().addAll(convertedContent);

            // 마지막 섹션이 아니면 페이지 나누기 추가
            if (i < htmlSections.length - 1) {
                addPageBreak(wordPackage);
                System.out.println("페이지 나누기 추가: 섹션 " + (i + 1) + " 이후");
            }
        }

        wordPackage.save(new File(outputPath));
        System.out.println("변환 완료: " + outputPath);
    }

    private static void addPageBreak(WordprocessingMLPackage wordPackage) {
        MainDocumentPart mdp = wordPackage.getMainDocumentPart();
        ObjectFactory factory = Context.getWmlObjectFactory();

        // 페이지 나누기를 위한 Paragraph 생성
        P paragraph = factory.createP();
        R run = factory.createR();
        Br br = factory.createBr();
        br.setType(STBrType.PAGE);

        run.getContent().add(br);
        paragraph.getContent().add(run);

        mdp.getContent().add(paragraph);
    }

    public static void main(String[] args) {
        try {
            // 사용 예시 1: 파일 리스트를 직접 지정 (순서대로 적용됨)
            // base.css가 먼저 적용되고, table.css가 나중에 덮어씀
            List<String> myCssList = new ArrayList<>();
            myCssList.add("./css/quill.snow.css");
            myCssList.add("./css/quill-table-better.css");

            // 사용 예시 2: 특정 폴더의 모든 CSS 자동 로드
            // List<String> myCssList = getCssFilesInDirectory("./css");

            convert("test_real.html", myCssList, "output_multi_css.docx");

        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}