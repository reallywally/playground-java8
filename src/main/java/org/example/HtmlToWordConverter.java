package org.example;

import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.convert.in.xhtml.XHTMLImporterImpl;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.scilab.forge.jlatexmath.TeXFormula;
import org.scilab.forge.jlatexmath.TeXConstants;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * HTML 파일을 Word 문서로 변환하는 예제
 * Java 8 + docx4j 라이브러리 사용
 */
public class HtmlToWordConverter {

    public static void main(String[] args) throws Exception {
        String html = loadHtml("source.html"); // Quill HTML을 로드

        // 1️⃣ HTML 파싱
        Document doc = Jsoup.parse(html);
        Elements formulas = doc.select("span.ql-formula");

        AtomicInteger index = new AtomicInteger(1);
        for (Element formulaEl : formulas) {
            String latex = formulaEl.attr("data-value");
            String imgFileName = "C:/rim/formula_" + index.getAndIncrement() + ".png";

            // 2️⃣ LaTeX → PNG 변환
            generateLatexImage(latex, imgFileName);

            // 3️⃣ 수식 span을 <img>로 교체
            Element imgEl = new Element("img");
            imgEl.attr("src", imgFileName);
            imgEl.attr("style", "vertical-align: middle;");
            formulaEl.replaceWith(imgEl);
        }

        doc.outputSettings()
                .syntax(Document.OutputSettings.Syntax.xml)
                .escapeMode(org.jsoup.nodes.Entities.EscapeMode.xhtml);

        // 4️⃣ 수정된 HTML을 Word로 변환
        WordprocessingMLPackage wordMLPackage = WordprocessingMLPackage.createPackage();
        XHTMLImporterImpl importer = new XHTMLImporterImpl(wordMLPackage);
        wordMLPackage.getMainDocumentPart().getContent().addAll(importer.convert(doc.html(), null));

        wordMLPackage.save(new File("QuillWithMath.docx"));
        System.out.println("✅ Word 파일 생성 완료: QuillWithMath.docx");
    }

    private static String loadHtml(String path) throws IOException {
        return new String(java.nio.file.Files.readAllBytes(new File(path).toPath()), "UTF-8");
    }

    private static void generateLatexImage(String latex, String outputPath) throws IOException {
        TeXFormula formula = new TeXFormula(latex);
        BufferedImage image = (BufferedImage) formula.createBufferedImage(
                TeXConstants.STYLE_DISPLAY, 12, Color.BLACK, Color.WHITE);
        ImageIO.write(image, "png", new File(outputPath));
    }
}