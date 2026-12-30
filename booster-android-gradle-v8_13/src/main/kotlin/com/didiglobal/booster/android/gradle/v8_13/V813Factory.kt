package com.didiglobal.booster.android.gradle.v8_13

import com.android.repository.Revision
import com.didiglobal.booster.gradle.AGPInterface
import com.didiglobal.booster.gradle.AGPInterfaceFactory
import com.google.auto.service.AutoService

@AutoService(AGPInterfaceFactory::class)
class V813Factory : AGPInterfaceFactory {

    override val revision: Revision = Revision(8, 13, 0)

    override fun newAGPInterface(): AGPInterface = V813

}
