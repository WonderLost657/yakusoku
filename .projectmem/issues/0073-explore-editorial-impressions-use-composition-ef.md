# #0073 Explore editorial impressions use composition effects. Check viewport and inactive navigation before attribution.

- 2026-12-13T16:17:00Z `issue`: Explore editorial impressions use composition effects. Check viewport and inactive navigation before attribution.
- 2026-12-13T16:36:37Z `attempt`: Replaced composition-triggered impressions with onFirstVisible on five card paths and checked selected tabs. (worked)
- 2026-12-13T16:36:43Z `fix`: composedRecommendationCountsOnlyAfterScrollingIntoView and YTIE impression deduplication passed. Native transitions remain a manual check.
