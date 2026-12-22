package archmap.model

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class SchemaVersionTest {
    @Test
    fun `schema constants match v1 contract`() {
        assertThat(SCHEMA_VERSION).isEqualTo("1.0.0")
        assertThat(DIAGRAM_KIND).isEqualTo("architecture-diagram")
    }
}
