package com.planly.notifier.application.service;

import com.planly.notifier.domain.enums.ScheduleSourceType;
import com.planly.notifier.domain.exception.ScheduleValidationException;
import com.planly.notifier.domain.port.ScheduleParser;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class ScheduleParserRegistry {

    private final Map<ScheduleSourceType, ScheduleParser> parsers;

    public ScheduleParserRegistry(List<ScheduleParser> parserList) {
        Map<ScheduleSourceType, ScheduleParser> map = new EnumMap<>(ScheduleSourceType.class);
        for (ScheduleParser parser : parserList) {
            map.put(parser.sourceType(), parser);
        }
        this.parsers = Map.copyOf(map);
    }

    public ScheduleParser getParser(ScheduleSourceType sourceType) {
        ScheduleParser parser = parsers.get(sourceType);
        if (parser == null) {
            throw new ScheduleValidationException("Unsupported schedule source type: " + sourceType);
        }
        return parser;
    }
}
