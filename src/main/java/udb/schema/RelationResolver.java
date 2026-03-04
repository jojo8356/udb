package udb.schema;

import java.util.List;
import java.util.Map;

public final class RelationResolver {

    private RelationResolver() {}

    public static void resolve(Map<Class<?>, ModelMeta> models) {
        for (ModelMeta meta : models.values()) {
            for (RelationMeta rel : meta.relations()) {
                ModelMeta target = models.get(rel.targetModel());
                if (target == null) continue;

                if (rel.type() == RelationType.ONE_TO_MANY) {
                    // Check if the target has a matching ManyToOne back
                    resolveOneToMany(meta, rel, target);
                }
            }
        }
    }

    private static void resolveOneToMany(ModelMeta source, RelationMeta rel, ModelMeta target) {
        // Look for a ManyToOne relation in target that points back to source
        for (RelationMeta targetRel : target.relations()) {
            if (targetRel.type() == RelationType.MANY_TO_ONE
                    && targetRel.targetModel() == source.modelClass()) {
                // Found the back-reference — they're linked
                return;
            }
        }

        // Check if target has List<source> — that would make it ManyToMany
        for (RelationMeta targetRel : target.relations()) {
            if (targetRel.type() == RelationType.ONE_TO_MANY
                    && targetRel.targetModel() == source.modelClass()) {
                // Both sides have List<Other> → ManyToMany
                // Update both sides (handled at a higher level via join table detection)
                return;
            }
        }
    }
}
