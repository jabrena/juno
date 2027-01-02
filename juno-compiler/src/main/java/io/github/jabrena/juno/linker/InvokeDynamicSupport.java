package io.github.jabrena.juno.linker;

import io.github.jabrena.juno.CompileException;
import io.github.jabrena.juno.bytecode.Instruction;
import io.github.jabrena.juno.classfile.JavaClass;
import io.github.jabrena.juno.classfile.MethodHandleRef;
import io.github.jabrena.juno.classfile.MethodRef;
import io.github.jabrena.juno.intrinsic.IntrinsicRegistry;

import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Validates reachable invokedynamic sites and registers their generated-method dependencies.
 *
 * @since 0.1.0
 */
final class InvokeDynamicSupport {
    private final IntrinsicRegistry intrinsicRegistry = new IntrinsicRegistry();

    private final LambdaResolver lambdaResolver = new LambdaResolver();
    private final StringConcatResolver stringConcatResolver = new StringConcatResolver();
    private final ObjectMethodsResolver objectMethodsResolver = new ObjectMethodsResolver();

    void register(LinkedMethod linked, Instruction instruction, Map<String, JavaClass> classes,
                  Set<String> instantiatedClasses, Map<LambdaCallSite, LambdaSite> lambdaSites,
                  Consumer<MethodRef> implementationEnqueuer) {
        if (stringConcatResolver.supports(linked, instruction)) {
            stringConcatResolver.resolve(linked, instruction);
            return;
        }
        if (objectMethodsResolver.supports(linked, instruction)) {
            ObjectMethodsSite site = objectMethodsResolver.resolve(linked, instruction, classes);
            implementationEnqueuer.accept(new MethodRef(site.className(), site.operation().methodName(),
                    site.operation().descriptor()));
            for (ObjectMethodsSite.Component component : site.components()) {
                if (isRecord(component.descriptor(), classes)) {
                    implementationEnqueuer.accept(new MethodRef(referenceName(component.descriptor()),
                            site.operation().methodName(), site.operation().descriptor()));
                }
            }
            return;
        }
        MethodRef caller = linked.method().reference();
        if (lambdaResolver.targetsInterface(linked, instruction, StructuredTaskSupport.JOINER)) {
            throw new CompileException(caller.displayName() + " at bytecode offset "
                    + instruction.offset() + ": Juno's JDK 27 StructuredTaskScope subset does not support "
                    + "custom Joiner implementations");
        }
        LambdaSite lambda = lambdaResolver.resolve(linked, instruction, classes);
        lambdaSites.put(lambda.callSite(), lambda);
        MethodRef implementation = lambda.implementation().method();
        if (lambda.implementation().referenceKind() == MethodHandleRef.REF_NEW_INVOKE_SPECIAL) {
            instantiatedClasses.add(implementation.owner());
        }
        if (intrinsicRegistry.isIntrinsic(implementation)) {
            throw new CompileException(caller.displayName() + " at bytecode offset "
                    + instruction.offset() + ": method references to Juno intrinsics are not supported yet: "
                    + implementation.displayName());
        }
        implementationEnqueuer.accept(implementation);
    }

    private boolean isRecord(String descriptor, Map<String, JavaClass> classes) {
        if (!descriptor.startsWith("L") || !descriptor.endsWith(";")) {
            return false;
        }
        JavaClass type = classes.get(referenceName(descriptor));
        return type != null && type.isRecord();
    }

    private String referenceName(String descriptor) {
        return descriptor.substring(1, descriptor.length() - 1);
    }
}
