package it.unimib.unimibmodules.repository;

import it.unimib.unimibmodules.model.*;
import org.junit.Test;
import org.mockito.Answers;
import org.springframework.dao.IncorrectResultSizeDataAccessException;

import java.util.*;
import java.util.stream.Collectors;

import static org.junit.Assert.*;
import static org.mockito.Mockito.mock;

public class SurveyRepositoryImplTest {

    private static SurveyQuestions link(int surveyId, int questionId) {
        Survey survey = new Survey();
        survey.setId(surveyId);

        Question question = new Question();
        question.setId(questionId);

        SurveyQuestions relation = new SurveyQuestions();
        relation.setSurvey(survey);
        relation.setQuestion(question);

        return relation;
    }

    private static Set<SurveyQuestions> links(int surveyId, int... ids) {
        Set<SurveyQuestions> result = new LinkedHashSet<>();
        for (int id : ids) {
            result.add(link(surveyId, id));
        }
        return result;
    }

    private static class Fixture {

        final List<SurveyQuestions> rows = new ArrayList<>();
        int nextId = 100;
        int singleReads = 0;
        int bulkReads = 0;
        int saves = 0;

        List<SurveyQuestions> forSurvey(int id) {
            return rows.stream()
                .filter(s -> s.getSurvey().getId() == id)
                .collect(Collectors.toList());
        }

        List<Integer> ids(int id) {
            return forSurvey(id).stream()
                .map(s -> s.getQuestion().getId())
                .sorted()
                .collect(Collectors.toList());
        }

        void seed(int surveyId, int questionId) {
            SurveyQuestions s = link(surveyId, questionId);
            s.setId(nextId++);
            rows.add(s);
        }

        final SurveyQuestionsDAO dao = mock(
            SurveyQuestionsDAO.class, invocation -> {

            switch (invocation.getMethod().getName()) {

                case "questionHandler": {
                    singleReads++;
                    int q = invocation.getArgument(0);
                    int s = invocation.getArgument(1);

                    List<SurveyQuestions> found = forSurvey(s).stream()
                        .filter(x -> x.getQuestion().getId() == q)
                        .collect(Collectors.toList());

                    if (found.size() > 1) {
                        throw new IncorrectResultSizeDataAccessException(
                            1, found.size());
                    }

                    return found.isEmpty() ? null : found.get(0);
                }

                case "questionIdsBySurvey":
                    bulkReads++;
                    return ids(invocation.getArgument(0));

                case "questionBySurvey":
                    return forSurvey(invocation.getArgument(0));

                case "questionNotIn": {
                    List<Integer> wanted = invocation.getArgument(0);
                    int s = invocation.getArgument(1);

                    return forSurvey(s).stream()
                        .filter(x -> !wanted.contains(
                            x.getQuestion().getId()))
                        .collect(Collectors.toList());
                }

                case "save": {
                    SurveyQuestions s = invocation.getArgument(0);
                    if (s.getId() == 0) {
                        s.setId(nextId++);
                    }

                    rows.removeIf(x -> x.getId() == s.getId());
                    rows.add(s);
                    saves++;
                    return s;
                }

                case "delete":
                    rows.remove((SurveyQuestions) invocation.getArgument(0));
                    return null;

                default:
                    return Answers.RETURNS_DEFAULTS.answer(invocation);
            }
        });

        final SurveyRepositoryImpl repo =
            new SurveyRepositoryImpl(null, dao, null);
    }

    @Test
    public void addRemoveAndPreserveOtherSurvey() throws Exception {
        Fixture f = new Fixture();

        f.seed(1, 1);
        f.seed(1, 2);
        f.seed(2, 9);

        f.repo.modifyQuestions(links(1, 2, 3), 1);

        assertEquals(Arrays.asList(2, 3), f.ids(1));
        assertEquals(Collections.singletonList(9), f.ids(2));
    }

    @Test
    public void emptyListRemovesAllQuestions() throws Exception {
        Fixture f = new Fixture();

        f.seed(1, 1);
        f.seed(1, 2);
        f.seed(2, 9);

        f.repo.modifyQuestions(Collections.emptySet(), 1);

        assertTrue(f.ids(1).isEmpty());
        assertEquals(Collections.singletonList(9), f.ids(2));
    }

    @Test
    public void duplicateInputDoesNotCreateDuplicateLinks() throws Exception {
        Fixture f = new Fixture();

        f.repo.modifyQuestions(links(1, 3, 3), 1);

        assertEquals(Collections.singletonList(3), f.ids(1));
        assertEquals(1, f.saves);
    }

    @Test
    public void repeatedUpdateIsIdempotent() throws Exception {
        Fixture f = new Fixture();

        f.repo.modifyQuestions(links(1, 1, 2), 1);
        int savesBefore = f.saves;

        f.repo.modifyQuestions(links(1, 1, 2), 1);

        assertEquals(Arrays.asList(1, 2), f.ids(1));
        assertEquals(savesBefore, f.saves);
    }

    @Test
    public void unchangedTwentyQuestions() throws Exception {
        Fixture f = new Fixture();
        int[] requested = new int[20];

        for (int i = 0; i < 20; i++) {
            requested[i] = i + 1;
            f.seed(1, i + 1);
        }

        f.repo.modifyQuestions(links(1, requested), 1);

        assertEquals(20, f.ids(1).size());
        assertEquals(0, f.saves);

        System.out.println(
            "LOOKUP_20 individual=" + f.singleReads
            + " bulk=" + f.bulkReads
        );
    }

    @Test
    public void existingDuplicateIsRejected() throws Exception {
        Fixture f = new Fixture();

        f.seed(1, 1);
        f.seed(1, 1);

        try {
            f.repo.modifyQuestions(links(1, 1), 1);
            fail("Expected duplicate association exception");
        } catch (IncorrectResultSizeDataAccessException expected) {
            assertEquals(2, f.ids(1).size());
        }
    }
}
