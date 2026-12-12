package com.examples.codesmells.dispensables.speculativegenerality.before;

import java.util.List;
import java.util.Map;

/**
 * Smell: Speculative Generality — an interface, an abstract base class and a factory were added
 * "in case we need more formats one day". There is still only CSV, and the options map is always empty.
 */
public interface ReportExporter {

    String export(List<String> rows, Map<String, Object> options);

    abstract class AbstractReportExporter implements ReportExporter {
        protected String separator() {
            return ",";
        }
    }

    class CsvReportExporter extends AbstractReportExporter {
        @Override
        public String export(List<String> rows, Map<String, Object> options) {
            return String.join("\n", rows);
        }
    }

    final class ReportExporterFactory {
        private ReportExporterFactory() {}

        public static ReportExporter create(String format) {
            if ("csv".equals(format)) {
                return new CsvReportExporter();
            }
            throw new UnsupportedOperationException("Only csv is supported");
        }
    }
}
