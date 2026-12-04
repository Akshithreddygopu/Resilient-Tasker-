package com.resilienttasker.task;

import com.resilienttasker.model.enums.TaskType;
import org.springframework.stereotype.Component;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Component
public class TaskHandlerRegistry {

    private final Map<TaskType, TaskHandler> handlerMap = new EnumMap<>(TaskType.class);

    public TaskHandlerRegistry(List<TaskHandler> handlers) {
        for (TaskHandler handler : handlers) {
            handlerMap.put(handler.getTaskType(), handler);
        }
    }

    public TaskHandler getHandler(TaskType type) {
        TaskHandler handler = handlerMap.get(type);
        if (handler == null) {
            throw new IllegalArgumentException("No TaskHandler registered for task type: " + type);
        }
        return handler;
    }
}
