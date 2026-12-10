// Theory: knowledge/03-concurrency/executors.md
// Theory: knowledge/01-java-core/exceptions.md

package edu.labs.cache;

/** Caller-provided, independent, cooperative computation. */
@FunctionalInterface
public interface Loader {
    String load(String key) throws Exception;
}
