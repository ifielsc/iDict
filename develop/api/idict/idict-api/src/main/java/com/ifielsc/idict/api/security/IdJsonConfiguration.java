// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.api.security;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.ifielsc.idict.contract.BatchDeleteRequest;
import com.ifielsc.idict.contract.role.RoleRequest;
import com.ifielsc.idict.contract.user.UserRequest;

import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.util.List;

/** IDs use explicit string contracts; business numeric values retain normal Jackson semantics. */
@Configuration
public class IdJsonConfiguration {
    public static class StrictStringId extends JsonDeserializer<String> {
        @Override
        public String deserialize(JsonParser parser, DeserializationContext context)
                throws IOException {
            if (!parser.hasToken(JsonToken.VALUE_STRING))
                return context.reportInputMismatch(
                        String.class, "ID and revision must be JSON strings");
            return parser.getText();
        }
    }

    abstract static class RevisionMixin {
        @JsonDeserialize(using = StrictStringId.class)
        public String revision;
    }

    abstract static class ReadAccountMixin extends RevisionMixin {
        @JsonDeserialize(using = StrictStringId.class)
        public String sourceRevision;

        @com.fasterxml.jackson.annotation.JsonAnySetter
        public abstract void rejectUnknown(String key, Object value);
    }

    abstract static class UserMixin extends RevisionMixin {
        @JsonDeserialize(contentUsing = StrictStringId.class)
        public List<String> roleIds;
    }

    abstract static class BatchMixin {
        @JsonDeserialize(contentUsing = StrictStringId.class)
        public List<String> ids;
    }

    abstract static class CategoryMixin extends RevisionMixin {
        @JsonDeserialize(using = StrictStringId.class)
        public String parentId;
    }

    abstract static class CategoryTargetMixin extends RevisionMixin {
        @JsonDeserialize(using = StrictStringId.class)
        public String categoryId;
    }

    abstract static class GrantMixin extends RevisionMixin {
        @JsonDeserialize(using = StrictStringId.class)
        public String sourceId;
    }

    abstract static class ParameterMixin {
        @JsonDeserialize(using = StrictStringId.class)
        public String value;
    }

    @Bean
    Jackson2ObjectMapperBuilderCustomizer stringIdentifiers() {
        return builder ->
                builder.mixIn(UserRequest.class, UserMixin.class)
                        .mixIn(
                                com.ifielsc.idict.contract.sample.SampleConfigRequest.class,
                                ReadAccountMixin.class)
                        .mixIn(
                                com.ifielsc.idict.contract.sample.SampleRuleRequest.class,
                                RevisionMixin.class)
                        .mixIn(
                                com.ifielsc.idict.contract.sample.ScheduleRequest.class,
                                RevisionMixin.class)
                        .mixIn(
                                com.ifielsc.idict.contract.sample.QueryParameter.class,
                                ParameterMixin.class)
                        .mixIn(RoleRequest.class, RevisionMixin.class)
                        .mixIn(
                                com.ifielsc.idict.contract.source.SourceRequest.class,
                                RevisionMixin.class)
                        .mixIn(BatchDeleteRequest.class, BatchMixin.class)
                        .mixIn(
                                com.ifielsc.idict.contract.RevisionRequest.class,
                                RevisionMixin.class)
                        .mixIn(
                                com.ifielsc.idict.contract.knowledge.NoteRequest.class,
                                RevisionMixin.class)
                        .mixIn(
                                com.ifielsc.idict.contract.knowledge.CategoryRequest.class,
                                CategoryMixin.class)
                        .mixIn(
                                com.ifielsc.idict.contract.knowledge.RuleRequest.class,
                                CategoryTargetMixin.class)
                        .mixIn(
                                com.ifielsc.idict.contract.knowledge.AssignmentRequest.class,
                                CategoryTargetMixin.class)
                        .mixIn(
                                com.ifielsc.idict.contract.permission.GrantRequest.class,
                                GrantMixin.class);
    }
}
