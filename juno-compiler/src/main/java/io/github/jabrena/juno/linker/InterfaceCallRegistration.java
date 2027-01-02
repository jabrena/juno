package io.github.jabrena.juno.linker;

import io.github.jabrena.juno.bytecode.Instruction;
import io.github.jabrena.juno.classfile.JavaClass;
import io.github.jabrena.juno.classfile.MethodRef;
import io.github.jabrena.juno.intrinsic.IntrinsicRegistry;

import java.util.Collection;
import java.util.Map;

/**
 * Keeps intrinsic interface calls out of ordinary closed-world dispatch resolution.
 *
 * @since 0.1.0
 */
final class InterfaceCallRegistration {
    private final IntrinsicRegistry intrinsicRegistry = new IntrinsicRegistry();


    void register(LinkedMethod linked, Instruction instruction, MethodRef called,
                         Map<String, JavaClass> classes, Collection<LambdaSite> lambdaSites,
                         Map<InterfaceCallSite, MethodRef> interfaceCalls,
                         InterfaceDispatchResolver resolver) {
        if (intrinsicRegistry.isIntrinsic(called) || ClojureSupport.isLowered(called)) return;
        resolver.validateCall(linked, instruction, called, classes, lambdaSites);
        interfaceCalls.put(new InterfaceCallSite(linked.method().reference(), instruction.offset()), called);
    }

    /** Keeps ordinary {@code invokevirtual} sites in the same closed-world dispatch table as interfaces. */
    void registerVirtual(LinkedMethod linked, Instruction instruction, MethodRef called,
                         Map<String, JavaClass> classes, Map<InterfaceCallSite, MethodRef> calls,
                         InterfaceDispatchResolver resolver) {
        if (intrinsicRegistry.isIntrinsic(called) || ClojureSupport.isLowered(called)) return;
        resolver.validateVirtualCall(linked, instruction, called, classes);
        calls.put(new InterfaceCallSite(linked.method().reference(), instruction.offset()), called);
    }
}
