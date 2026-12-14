# M4.5B · Local media adapters

YTIE schema 147 to 148 adds reading observations and local choices in the frozen profile's intelligence database. Anime event IDs, editions, feature tables and synchronization projections retain their previous meanings. The manga progress database is unchanged.

The reading adapter passes source-provided genres through SemanticFeatureExtractor and the existing taxonomy deduplicator. Provenance includes the work, source, structured extraction, relevance and confidence. Classification requires an unambiguous explicit metadata label. Spoiler features are omitted. Unknown tags and missing annotations contribute nothing.

Legacy model fields named canonicalAnimeKey carry a namespaced reading key only inside isolated in-memory ranking and fusion calls. AniList tracker search results do not prove catalogue availability or identity. The M3 candidates have no verified provider binding. Use source-local identity, never a title join. Translation and edition boundaries follow source records. No metadata calls, page analysis or work-to-chapter propagation.
