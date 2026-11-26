package uk.co.siland.culvery.provider.door_reolink.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import uk.co.siland.culvery.capability.door.DoorProvider
import uk.co.siland.culvery.core.plugin.Startable
import uk.co.siland.culvery.provider.door_reolink.ReolinkListener
import uk.co.siland.culvery.provider.door_reolink.ReolinkProvider

@Module
@InstallIn(SingletonComponent::class)
internal abstract class ReolinkModule {
    @Binds
    @IntoSet
    abstract fun provider(impl: ReolinkProvider): DoorProvider

    @Binds
    @IntoSet
    abstract fun listener(impl: ReolinkListener): Startable
}
