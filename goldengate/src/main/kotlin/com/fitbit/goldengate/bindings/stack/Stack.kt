// Copyright 2017-2020 Fitbit, Inc. (Apache-2.0)
// Optional tlsKeyResolver patch adapted from davort/airbuzz.



package com.fitbit.goldengate.bindings.stack

import androidx.annotation.Keep
import androidx.annotation.VisibleForTesting
import com.fitbit.goldengate.bindings.DataSinkDataSource
import com.fitbit.goldengate.bindings.GoldenGateNativeException
import com.fitbit.goldengate.bindings.GoldenGateNativeResult
import com.fitbit.goldengate.bindings.NativeReference
import com.fitbit.goldengate.bindings.dtls.DtlsProtocolStatus
import com.fitbit.goldengate.bindings.dtls.DtlsProtocolStatus.TlsProtocolState
import com.fitbit.goldengate.bindings.dtls.DtlsProtocolStatus.TlsProtocolState.TLS_STATE_UNKNOWN
import com.fitbit.goldengate.bindings.dtls.TlsKeyResolver
import com.fitbit.goldengate.bindings.dtls.TlsKeyResolverRegistry
import com.fitbit.goldengate.bindings.node.NodeKey
import io.reactivex.Observable
import io.reactivex.subjects.BehaviorSubject
import timber.log.Timber
import java.io.Closeable
import java.net.Inet4Address
import java.util.concurrent.atomic.AtomicBoolean

const val GATT_HEADER_SIZE = 3

class Stack constructor(
        private val nodeKey: NodeKey<*>,
        private val transportSinkPtr: Long,
        private val transportSourcePtr: Long,
        private val stackConfig: StackConfig = DtlsSocketNetifGattlink(),
        private val isNode: Boolean = false,
        private val tlsKeyResolver: TlsKeyResolver = TlsKeyResolverRegistry.resolvers
) : NativeReference, DataSinkDataSource, Closeable {

    private val stackStarted = AtomicBoolean(false)
    private val stackClosed = AtomicBoolean(false) 
    private val dtlsEventSubject = BehaviorSubject.create<DtlsProtocolStatus>()
    private val stackEventSubject = BehaviorSubject.create<StackEvent>()

    var lastDtlsState: TlsProtocolState = TLS_STATE_UNKNOWN
    var lastStackEvent: StackEvent = StackEvent.Unknown

    override val thisPointer: Long

    init {
        thisPointer = createStack()
        attachEventListener()
    }

    private fun createStack(): Long {
        val stackCreationResult = create(
            nodeKey,
            stackConfig.configDescriptor,
            isNode,
            transportSinkPtr,
            transportSourcePtr,
            stackConfig.localAddress,
            stackConfig.localPort,
            stackConfig.remoteAddress,
            stackConfig.remotePort,
            tlsKeyResolver
        )
        if(stackCreationResult.result < 0 ) {
            val error = GoldenGateNativeResult.getNativeResultFrom(stackCreationResult.result)
            throw GoldenGateNativeException(error.title, stackCreationResult.result)
        } else {
            return stackCreationResult.stackPointer
        }
    }

    private fun attachEventListener() {
        val attachResult = attachEventListener(selfPtr = thisPointer)
        if(attachResult < 0) {
            Timber.w("Failed to attach DTLS event listener to stack $attachResult")
        }
    }

    val dtlsEventObservable: Observable<DtlsProtocolStatus>
        get() = dtlsEventSubject

    val stackEventObservable: Observable<StackEvent>
        get() = stackEventSubject

    fun start() {
        if (!stackStarted.getAndSet(true)) {
            start(thisPointer)
        } else {
            Timber.w("Ignoring as Stack is already started")
        }
    }

    fun updateMtu(mtu: Int): Boolean {
        if (stackClosed.get()) {
            Timber.w("Not updating MTU. Stack started?: ${stackStarted.get()} Stack closed?: ${stackClosed.get()}")
            return false
        }
        val success = updateMtu(mtu - GATT_HEADER_SIZE, thisPointer)
        Timber.d("Updated stack MTU. Success?: $success new stack mtu: $mtu - $GATT_HEADER_SIZE")
        return success
    }

    private fun throwIfClosed() {
        if (stackClosed.get()) {
            throw IllegalStateException("This stack is either closed or not started. Started?: ${stackStarted.get()} Closed:? ${stackClosed.get()}")
        }
    }

    override fun getAsDataSinkPointer(): Long {
        throwIfClosed()
        return getTopPortAsDataSink(thisPointer)
    }

    override fun getAsDataSourcePointer(): Long {
        throwIfClosed()
        return getTopPortAsDataSource(thisPointer)
    }

    override fun close() {
        if (stackClosed.getAndSet(true)) { 
            Timber.i("Stack already closed")
            return
        }
        Timber.d("Closing stack")
        destroy(thisPointer)
    }

    @VisibleForTesting
    @Keep
    fun onDtlsStatusChange(tlsState: Int, tlsLastError: Int, pskIdentity: ByteArray) {
        Timber.d("DTLS state change received tlsState: $tlsState, tlsLastError: $tlsLastError, pskIdentity: $pskIdentity")
        val dtlsProtocolStatus = DtlsProtocolStatus(tlsState, tlsLastError, String(pskIdentity))
        lastDtlsState = dtlsProtocolStatus.state
        dtlsEventSubject.onNext(dtlsProtocolStatus)
    }

    @VisibleForTesting
    @Keep
    fun onStackEvent(eventId: Int, data: Int) {
        Timber.d("Received StackEvent $eventId")
        val stackEvent = StackEvent.parseStackEvent(eventId, data)
        lastStackEvent = stackEvent
        stackEventSubject.onNext(stackEvent)
    }

    private external fun create(
            nodeKey: NodeKey<*>,
            descriptor: String,
            isNode: Boolean,
            transportSinkPtr: Long,
            transportSourcePtr: Long,
            localAddress: Inet4Address,
            localPort: Int,
            remoteAddress: Inet4Address,
            remotePort: Int,
            tlsKeyResolver: TlsKeyResolver
    ): StackCreationResult

    private external fun destroy(selfPtr: Long)
    private external fun start(selfPtr: Long)
    private external fun attachEventListener(clazz: Class<Stack> = Stack::class.java, selfPtr: Long): Int
    private external fun getTopPortAsDataSink(selfPtr: Long): Long
    private external fun getTopPortAsDataSource(selfPtr: Long): Long

    private external fun updateMtu(mtu: Int, selfPtr: Long): Boolean
}
