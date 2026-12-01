package test.cache;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static test.cache.CP.*;

class ListTransferKindsTest {
    @Test void rejectedListFactoriesLeaveTheirInputsDetached() {
        var detached = Node(1);
        var attached = Node(2);
        var owner = NodeList(attached);
        assertThrows(Error.class, () -> NodeList(detached, attached));
        assertNull(detached.getParent());
        assertSame(owner, attached.getParent());

        assertThrows(Error.class, () -> NodeList(() -> List.of(detached, attached).iterator()));
        assertNull(detached.getParent());
        assertSame(detached, NodeList(detached).getFirst());
    }

    @Test void bulkMembershipUsesIdentityWhenTheCollectionDoes() {
        var kept = equalNode();
        var removed = equalNode();
        assertEquals(kept, removed);
        var identities = new IdentityHashMap<String, CPNode>();
        identities.put("present", removed);
        var references = ReferenceList(kept, removed);
        assertTrue(references.removeAll(identities.values()));
        assertSame(kept, references.getFirst());
        assertEquals(1, references.size());
        references.add(removed);
        assertTrue(references.retainAll(identities.values()));
        assertSame(removed, references.getFirst());
        assertEquals(1, references.size());
    }

    private static CPNode equalNode() {
        return (CPNode) Proxy.newProxyInstance(CPNode.class.getClassLoader(), new Class<?>[]{CPNode.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "equals" -> args[0] != null && args[0].getClass() == proxy.getClass();
                    case "hashCode" -> 1;
                    default -> throw new AssertionError(method);
                });
    }

    @Test void visitorsAndAttributeClearingFollowOwnedEdgesOnly() {
        var target = Node(1);
        var cached = target.object();
        var references = ReferenceList(target, null);
        var root = ReferenceRoot(references);
        var visited = new ArrayList<CPNode>();
        var recursive = new CPElement.DefaultVisitor() {
            @Override public void visit(CPNode node) { visited.add(node); }
        };
        references.accept(recursive);
        root.accept(recursive);
        new CPElement.IterativeVisitor() {
            @Override public void visit(CPNode node) { visited.add(node); }
        }.traverse(root);
        references.forEachElement(node -> fail("Reference list reported an owned child"));

        references.clearAttributes();
        assertSame(cached, target.object());
        assertTrue(visited.isEmpty());
        assertTrue(references.toString().contains("null"));
    }

    @Test void theBuiltInElementTypeUsesOwnedSlotsInConstructorsListsAndCodecs() {
        var child = Node(1);
        var list = GenericList(child);
        var replacement = Node(2);
        assertSame(child, list.set(0, replacement));
        assertNull(child.getParent());
        assertSame(list, replacement.getParent());

        var root = GenericNode(list);
        assertSame(list, root.get(0));
        assertSame(root, list.getParent());
        var copy = (CPGenericNode) CPNodeGraphs.freeze(root).materialize();
        assertTrue(root.structuralEquals(copy));
        assertNotSame(list, copy.getChild());
        assertSame(copy, copy.getChild().getParent());
    }

    @Test void indexedExactReplacementFindsTheFirstDuplicateReference() {
        var repeated = Node(1);
        var references = ReferenceList(repeated);
        for (int i = 0; i < 16; i++) references.add(Node(i));
        references.add(repeated);

        var replacement = Node(2);
        assertTrue(references.replaceExact(repeated, replacement));
        assertSame(replacement, references.getFirst());
        assertSame(repeated, references.getLast());
        assertTrue(references.replaceExact(repeated, replacement));
        assertSame(replacement, references.getLast());
        assertTrue(references.replaceExactByAll(replacement, List.of()));
        assertNotSame(replacement, references.getFirst());
        assertSame(replacement, references.getLast());
    }

    @Test void sortingNestedOwnedViewsKeepsParentsAndChangesOnlyTheRequestedRange() {
        var first = Node(10);
        var high = Node(3);
        var low = Node(1);
        var last = Node(0);
        var list = NodeList(first, high, low, last);
        var outer = list.subList(1, 4);
        var inner = outer.subList(0, 2);

        inner.sort(Comparator.comparingInt(CPNode::getNumber));

        assertEquals(List.of(first, low, high, last), list.stream().toList());
        assertEquals(List.of(low, high, last), outer);
        assertEquals(List.of(low, high), inner);
        assertSame(list, low.getParent());
        assertSame(list, high.getParent());
    }

    @Test
    void referenceListsCannotTransferOwnedChildren() {
        var node = Node(1);
        var owner = NodeList(node);
        var references = ReferenceList(node);
        var destination = ReferenceList();
        assertThrows(IllegalArgumentException.class, () -> destination.addAllMoved(references));
        assertThrows(IllegalArgumentException.class, () -> owner.addAllMoved(references));
        assertEquals(List.of(node), references.stream().toList());
        assertSame(owner, node.getParent());
        assertTrue(destination.isEmpty());
    }
}
