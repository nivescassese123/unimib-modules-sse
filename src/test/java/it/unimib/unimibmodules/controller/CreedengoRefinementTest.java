package it.unimib.unimibmodules.controller;

import it.unimib.unimibmodules.model.*;
import it.unimib.unimibmodules.service.PdfServiceImpl;

import com.itextpdf.text.pdf.PdfReader;
import com.itextpdf.text.pdf.parser.PdfTextExtractor;

import org.junit.Test;
import org.modelmapper.ModelMapper;

import java.lang.reflect.Field;
import java.util.*;

import static org.junit.Assert.*;

public class CreedengoRefinementTest {

    @Test
    public void compilationCodePreservesLegacySequence()
            throws Exception {

        UserController controller =
                new UserController(null, new ModelMapper(), null);

        Field random = UserController.class.getDeclaredField("rand");
        random.setAccessible(true);

        long seed = 123456L;

        random.set(controller, new Random(seed));

        Random reference = new Random(seed);

        String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ1234567890";

        for (int n = 0; n < 1000; n++) {

            StringBuilder expected = new StringBuilder();

            while (expected.length() < 18) {
                int index = (int) (
                    reference.nextFloat() * alphabet.length()
                );
                expected.append(alphabet.charAt(index));
            }

            String actual = controller.getSaltString();

            assertEquals(expected.toString(), actual);
            assertEquals(18, actual.length());
            assertTrue(actual.matches("[A-Z0-9]{18}"));
        }

        System.out.println("COMPILATION_CODE_EQUIVALENCE: 1000/1000");
    }

    private static class CountingList<E> extends AbstractList<E> {

        private final List<E> delegate;
        private int sizeCalls;

        CountingList(List<E> delegate) {
            this.delegate = delegate;
        }

        @Override
        public E get(int index) {
            return delegate.get(index);
        }

        @Override
        public int size() {
            sizeCalls++;
            return delegate.size();
        }
    }

    private static String extractText(byte[] pdf) throws Exception {

        PdfReader reader = new PdfReader(pdf);

        try {
            StringBuilder text = new StringBuilder();

            for (int i = 1; i <= reader.getNumberOfPages(); i++) {
                text.append(PdfTextExtractor.getTextFromPage(reader, i));
                text.append("\n");
            }

            return text.toString();

        } finally {
            reader.close();
        }
    }

    @Test
    public void pdfPreservesTextAndOrder() throws Exception {

        for (int n : new int[]{1, 20, 100}) {

            Survey survey = new Survey();
            survey.setName("SSE PDF Regression");

            List<Answer> fixture = new ArrayList<>();

            for (int i = 0; i < n; i++) {

                Question question = new Question();
                question.setText("QUESTION-" + i + "-END");
                question.setQuestionType(QuestionType.OPEN);

                Answer answer = new Answer();
                answer.setSurvey(survey);
                answer.setQuestion(question);
                answer.setText("ANSWER-" + i + "-END");

                fixture.add(answer);
            }

            CountingList<Answer> answers =
                    new CountingList<>(fixture);

            byte[] pdf = new PdfServiceImpl().createPDF(answers);

            String text = extractText(pdf);

            assertTrue(text.contains("SSE PDF Regression"));

            int previous = -1;

            for (int i = 0; i < n; i++) {

                int q = text.indexOf("QUESTION-" + i + "-END");
                int a = text.indexOf("ANSWER-" + i + "-END");

                assertTrue(q > previous);
                assertTrue(a > q);

                previous = a;
            }

            System.out.println(
                "PDF_SIZE_CALLS n=" + n
                + " count=" + answers.sizeCalls
            );

            System.out.println("PDF_CONTENT_" + n + ": PASS");
        }
    }
}
