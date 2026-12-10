package com.sixpack.user.infra.mongo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.sixpack.shared.tenant.TenantMongo;
import java.util.List;
import java.util.Map;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.query.Query;

/** Display names for many users are read in one query that loads only the name, never emails, phones or hashes. */
class MongoUserRepositoryNamesTest {

    @Test
    void readsOnlyTheNameFieldInOneQuery() {
        TenantMongo mongo = mock(TenantMongo.class);
        UserDocument asha = new UserDocument();
        asha.id = "u1";
        asha.name = "Asha Kumar";
        when(mongo.find(any(Query.class), eq(UserDocument.class))).thenReturn(List.of(asha));

        Map<String, String> names = new MongoUserRepository(mongo).findNamesByIds(List.of("u1", "u2"));

        assertThat(names).containsExactly(Map.entry("u1", "Asha Kumar"));
        ArgumentCaptor<Query> query = ArgumentCaptor.forClass(Query.class);
        verify(mongo).find(query.capture(), eq(UserDocument.class));
        assertThat(query.getValue().getFieldsObject()).isEqualTo(new Document("name", 1));
    }

    @Test
    void asksNothingForNoIds() {
        TenantMongo mongo = mock(TenantMongo.class);
        assertThat(new MongoUserRepository(mongo).findNamesByIds(List.of())).isEmpty();
        org.mockito.Mockito.verifyNoInteractions(mongo);
    }
}
