file_path = '/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/presentation/entries/anime/AnimeScreen.kt'

with open(file_path, 'r') as f:
    content = f.read()

# Replace AnimeScreenSmallImpl grid items
old_small = """                    item(
                        key = EntryScreenItem.DESCRIPTION_WITH_TAG,
                        contentType = EntryScreenItem.DESCRIPTION_WITH_TAG,
                        span = { GridItemSpan(maxLineSpan) },
                    ) {
                        ExpandableAnimeDescription(
                            defaultExpandState = state.isFromSource,
                            description = state.anime.description.takeIf { !it.isNullOrBlank() }
                                ?: state.anilistMedia?.description,
                            tagsProvider = { state.anime.genre },
                            onTagSearch = onTagSearch,
                            onCopyTagToClipboard = onCopyTagToClipboard,
                            relations = state.relatedAnime,
                            onRelatedClick = onRelatedAnimeClicked,
                            onRelatedLongClick = onRelatedAnimeLongClicked,
                            relatedDisplayMode = relatedAnimeDisplayMode,
                            modifier = Modifier.ignorePadding(offsetGridPaddingPx),
                            anilistMedia = state.anilistMedia,
                        )
                    }

                    item(
                        key = EntryScreenItem.ITEM_HEADER,
                        contentType = EntryScreenItem.ITEM_HEADER,
                        span = { GridItemSpan(maxLineSpan) },
                    ) {
                        val missingEpisodesCount = remember(episodes) {
                            episodes.map { it.episode.episodeNumber }.missingEntriesCount()
                        }
                        val missingSeasonsCount = remember(seasons) {
                            seasons.map { it.seasonAnime.anime.seasonNumber }.missingEntriesCount()
                        }
                        ItemHeader(
                            enabled = !isAnySelected,
                            itemCount = when (state.anime.fetchType) {
                                FetchType.Seasons -> seasons.size
                                FetchType.Episodes -> episodes.size
                            },
                            missingItemsCount = maxOf(missingEpisodesCount, missingSeasonsCount),
                            onClick = onFilterClicked,
                            isManga = false,
                            fetchType = state.anime.fetchType,
                            modifier = Modifier.ignorePadding(offsetGridPaddingPx),
                        )
                    }

                    when (state.anime.fetchType) {
                        FetchType.Seasons -> {
                            sharedSeasons(
                                anime = state.anime,
                                seasons = seasons,
                                containerHeight = containerHeightPx - toolbarHeight,
                                onSeasonClicked = onSeasonClicked,
                                onClickContinueWatching = onClickContinueWatching,
                                listItemModifier = Modifier.ignorePadding(offsetGridPaddingPx),
                            )
                        }

                        FetchType.Episodes -> {
                            if (state.airingTime > 0L) {
                                item(
                                    key = EntryScreenItem.AIRING_TIME,
                                    contentType = EntryScreenItem.AIRING_TIME,
                                    span = { GridItemSpan(maxLineSpan) },
                                ) {
                                    // Handles the second by second countdown
                                    var timer by remember { mutableLongStateOf(state.airingTime) }
                                    LaunchedEffect(key1 = timer) {
                                        if (timer > 0L) {
                                            delay(1000L)
                                            timer -= 1000L
                                        }
                                    }
                                    if (timer > 0L &&
                                        showNextEpisodeAirTime &&
                                        state.anime.status.toInt() != SAnime.COMPLETED
                                    ) {
                                        NextEpisodeAiringListItem(
                                            title = stringResource(
                                                AYMR.strings.display_mode_episode,
                                                formatEpisodeNumber(state.airingEpisodeNumber),
                                            ),
                                            date = formatTime(state.airingTime, useDayFormat = true),
                                            modifier = Modifier.ignorePadding(offsetGridPaddingPx),
                                        )
                                    }
                                }
                            }

                            sharedEpisodeItems(
                                anime = state.anime,
                                episodes = listItem,
                                isAnyEpisodeSelected = episodes.fastAny { it.selected },
                                showSummaries = state.showSummaries,
                                showPreviews = state.showPreviews,
                                episodeSwipeStartAction = episodeSwipeStartAction,
                                episodeSwipeEndAction = episodeSwipeEndAction,
                                listItemModifier = Modifier.ignorePadding(offsetGridPaddingPx),
                            )
                        }
                    }"""

new_small = """                    item(
                        key = "anime_segmented_tabs",
                        contentType = "anime_segmented_tabs",
                        span = { GridItemSpan(maxLineSpan) },
                    ) {
                        AnimeDetailsSegmentedTabs(
                            selectedTab = state.selectedTab,
                            onTabSelected = onSelectTab,
                            modifier = Modifier.ignorePadding(offsetGridPaddingPx),
                        )
                    }

                    if (state.selectedTab == 0) {
                        item(
                            key = EntryScreenItem.DESCRIPTION_WITH_TAG,
                            contentType = EntryScreenItem.DESCRIPTION_WITH_TAG,
                            span = { GridItemSpan(maxLineSpan) },
                        ) {
                            ExpandableAnimeDescription(
                                defaultExpandState = state.isFromSource,
                                description = state.anime.description.takeIf { !it.isNullOrBlank() }
                                    ?: state.anilistMedia?.description,
                                tagsProvider = { state.anime.genre },
                                onTagSearch = onTagSearch,
                                onCopyTagToClipboard = onCopyTagToClipboard,
                                relations = state.relatedAnime,
                                onRelatedClick = onRelatedAnimeClicked,
                                onRelatedLongClick = onRelatedAnimeLongClicked,
                                relatedDisplayMode = relatedAnimeDisplayMode,
                                modifier = Modifier.ignorePadding(offsetGridPaddingPx),
                                anilistMedia = state.anilistMedia,
                            )
                        }
                    } else {
                        item(
                            key = "anime_source_picker",
                            contentType = "anime_source_picker",
                            span = { GridItemSpan(maxLineSpan) },
                        ) {
                            AnimeSourcePicker(
                                selectedSourceId = state.selectedSourceId,
                                availableSources = state.availableExtensionSources,
                                onSourceSelected = onSelectSource,
                                modifier = Modifier.ignorePadding(offsetGridPaddingPx),
                            )
                        }

                        if (state.matchingStatus != AnimeScreenModel.MatchingStatus.Idle && state.matchingStatus != AnimeScreenModel.MatchingStatus.Failed) {
                            item(
                                key = "thinking_indicator",
                                contentType = "thinking_indicator",
                                span = { GridItemSpan(maxLineSpan) },
                            ) {
                                ProviderMatchingThinkingIndicator(
                                    status = state.matchingStatus,
                                    modifier = Modifier.ignorePadding(offsetGridPaddingPx),
                                )
                            }
                        }

                        if (state.matchingStatus == AnimeScreenModel.MatchingStatus.Failed || state.episodesError != null) {
                            item(
                                key = "source_error_card",
                                contentType = "source_error_card",
                                span = { GridItemSpan(maxLineSpan) },
                            ) {
                                SourceErrorCard(
                                    errorMessage = state.episodesError ?: "No unambiguous provider identity found. Matching failed safely.",
                                    onRetry = onRefresh,
                                    onChangeSource = { onSelectSource(null) },
                                    modifier = Modifier.ignorePadding(offsetGridPaddingPx),
                                )
                            }
                        } else if (state.selectedSourceId == null) {
                            item(
                                key = "empty_source_card",
                                contentType = "empty_source_card",
                                span = { GridItemSpan(maxLineSpan) },
                            ) {
                                val navigator = LocalNavigator.currentOrThrow
                                EmptySourceSelectionCard(
                                    hasAvailableSources = state.availableExtensionSources.isNotEmpty(),
                                    onOpenExtensionHub = { navigator.push(ExtensionHubScreen()) },
                                    modifier = Modifier.ignorePadding(offsetGridPaddingPx),
                                )
                            }
                        } else if (state.isEpisodesLoading) {
                            item(
                                key = "episodes_loading",
                                contentType = "episodes_loading",
                                span = { GridItemSpan(maxLineSpan) },
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(32.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator()
                                }
                            }
                        } else {
                            if (episodes.isNotEmpty() || seasons.isNotEmpty()) {
                                item(
                                    key = EntryScreenItem.ITEM_HEADER,
                                    contentType = EntryScreenItem.ITEM_HEADER,
                                    span = { GridItemSpan(maxLineSpan) },
                                ) {
                                    val missingEpisodesCount = remember(episodes) {
                                        episodes.map { it.episode.episodeNumber }.missingEntriesCount()
                                    }
                                    val missingSeasonsCount = remember(seasons) {
                                        seasons.map { it.seasonAnime.anime.seasonNumber }.missingEntriesCount()
                                    }
                                    ItemHeader(
                                        enabled = !isAnySelected,
                                        itemCount = when (state.anime.fetchType) {
                                            FetchType.Seasons -> seasons.size
                                            FetchType.Episodes -> episodes.size
                                        },
                                        missingItemsCount = maxOf(missingEpisodesCount, missingSeasonsCount),
                                        onClick = onFilterClicked,
                                        isManga = false,
                                        fetchType = state.anime.fetchType,
                                        modifier = Modifier.ignorePadding(offsetGridPaddingPx),
                                    )
                                }
                            }

                            when (state.anime.fetchType) {
                                FetchType.Seasons -> {
                                    sharedSeasons(
                                        anime = state.anime,
                                        seasons = seasons,
                                        containerHeight = containerHeightPx - toolbarHeight,
                                        onSeasonClicked = onSeasonClicked,
                                        onClickContinueWatching = onClickContinueWatching,
                                        listItemModifier = Modifier.ignorePadding(offsetGridPaddingPx),
                                    )
                                }

                                FetchType.Episodes -> {
                                    if (state.airingTime > 0L) {
                                        item(
                                            key = EntryScreenItem.AIRING_TIME,
                                            contentType = EntryScreenItem.AIRING_TIME,
                                            span = { GridItemSpan(maxLineSpan) },
                                        ) {
                                            // Handles the second by second countdown
                                            var timer by remember { mutableLongStateOf(state.airingTime) }
                                            LaunchedEffect(key1 = timer) {
                                                if (timer > 0L) {
                                                    delay(1000L)
                                                    timer -= 1000L
                                                }
                                            }
                                            if (timer > 0L &&
                                                showNextEpisodeAirTime &&
                                                state.anime.status.toInt() != SAnime.COMPLETED
                                            ) {
                                                NextEpisodeAiringListItem(
                                                    title = stringResource(
                                                        AYMR.strings.display_mode_episode,
                                                        formatEpisodeNumber(state.airingEpisodeNumber),
                                                    ),
                                                    date = formatTime(state.airingTime, useDayFormat = true),
                                                    modifier = Modifier.ignorePadding(offsetGridPaddingPx),
                                                )
                                            }
                                        }
                                    }

                                    sharedEpisodeItems(
                                        anime = state.anime,
                                        episodes = listItem,
                                        isAnyEpisodeSelected = episodes.fastAny { it.selected },
                                        showSummaries = state.showSummaries,
                                        showPreviews = state.showPreviews,
                                        episodeSwipeStartAction = episodeSwipeStartAction,
                                        episodeSwipeEndAction = episodeSwipeEndAction,
                                        listItemModifier = Modifier.ignorePadding(offsetGridPaddingPx),
                                    )
                                }
                            }
                        }
                    }"""

if old_small in content:
    content = content.replace(old_small, new_small)
    print("Replaced AnimeScreenSmallImpl successfully!")
else:
    print("Could not find old_small block in AnimeScreen.kt!")

with open(file_path, 'w') as f:
    f.write(content)
