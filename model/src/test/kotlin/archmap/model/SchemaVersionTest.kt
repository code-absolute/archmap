package archmap.model

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class SchemaVersionTest {
    @Test
    fun `schema version is 1_0_0`() {
        assertThat(SCHEMA_VERSION).isEqualTo("1.0.0")
    }
}
