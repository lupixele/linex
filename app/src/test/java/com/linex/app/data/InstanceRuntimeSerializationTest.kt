package com.linex.app.data

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class InstanceRuntimeSerializationTest {
    private val old = """{"id":"existing","name":"My Ubuntu","distro":"UBUNTU_JAMMY","desktop":"XFCE4","resolutionMode":"HD_720P"}"""
    @Test fun existingInstancesKeepTheirRootFilesystemRuntime() {
        val instance = Json.decodeFromString<LinuxInstance>(old)
        assertEquals(InstanceRuntime.PROOT, instance.runtime)
        assertNull(instance.vmImageId)
        assertEquals("existing", instance.id)
        assertEquals(DistroType.UBUNTU_JAMMY, instance.distro)
    }
    @Test fun vmImageIdentityAndAllocatedRamSurviveSettingsRoundTrip() {
        val instance = Json.decodeFromString<LinuxInstance>(old).copy(
            runtime = InstanceRuntime.FULL_VM, distro = DistroType.DEBIAN_TRIXIE_VM,
            vmImageId = "debian-trixie-desktop", ramAllocatedMb = 1536, memoryBudgetMode = MemoryBudgetMode.CUSTOM)
        assertEquals(instance, Json.decodeFromString<LinuxInstance>(Json.encodeToString(instance)))
    }
    @Test fun editingVmCannotConvertItToAContainerOrDropItsImage() {
        val vm = Json.decodeFromString<LinuxInstance>(old).copy(runtime = InstanceRuntime.FULL_VM,
            distro = DistroType.DEBIAN_TRIXIE_VM, vmImageId = "debian-trixie-desktop")
        assertEquals(vm, vm.applySettings(vm.copy(state = ContainerState.RUNNING)))
        assertThrows(IllegalArgumentException::class.java) { vm.applySettings(vm.copy(vmImageId = null)) }
        assertThrows(IllegalArgumentException::class.java) { vm.applySettings(vm.copy(runtime = InstanceRuntime.PROOT)) }
        assertThrows(IllegalArgumentException::class.java) { vm.applySettings(vm.copy(sessionMode = SessionMode.SHELL)) }
    }

    @Test fun switchingSessionPreservesTheInstalledImage() {
        val oldInstance = Json.decodeFromString<LinuxInstance>(old)
        assertEquals(SessionMode.DESKTOP, oldInstance.sessionMode)
        val shell = oldInstance.applySettings(oldInstance.copy(sessionMode = SessionMode.SHELL))
        assertEquals(oldInstance, shell.applySettings(oldInstance))
        assertThrows(IllegalArgumentException::class.java) { shell.applySettings(shell.copy(distro = DistroType.ALPINE)) }
    }

    @Test fun minimalAndCustomImagesDefaultToShell() {
        for (distro in listOf(DistroType.LOCAL_ROOTFS, DistroType.DEBIAN_BOOKWORM, DistroType.ALPINE)) {
            assertEquals(SessionMode.SHELL, distro.initialMode)
            val instance = Json.decodeFromString<LinuxInstance>(old).copy(distro = distro, sessionMode = distro.initialMode)
            assertEquals(instance, Json.decodeFromString<LinuxInstance>(Json.encodeToString(instance)))
        }
    }
    @Test fun restoreNeverSeedsUbuntuOrRewritesAnExistingBackend() {
        assertTrue(restoreLibrary(null).isEmpty())
        assertTrue(restoreLibrary("[]").isEmpty())
        assertThrows(IllegalArgumentException::class.java) { restoreLibrary(" ") }
        val saved = Json.decodeFromString<LinuxInstance>(old).copy(displayBackend = DisplayBackendPreference.RFB)
        assertThrows(IllegalArgumentException::class.java) { restoreLibrary(Json.encodeToString(listOf(saved, saved))) }
        assertThrows(IllegalArgumentException::class.java) { restoreLibrary(Json.encodeToString(listOf(saved.copy(id = "../escape")))) }
        val vm = saved.copy(id = "vm", distro = DistroType.DEBIAN_TRIXIE_VM,
            runtime = InstanceRuntime.FULL_VM, vmImageId = "debian-trixie-desktop")
        for (instances in listOf(listOf(vm), listOf(saved, vm))) {
            assertEquals(instances, restoreLibrary(Json.encodeToString(instances)))
        }
    }
}
