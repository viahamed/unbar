// TabRouter.swift — which tab the app shows.
//
// Home's "Change server" button switches to the Servers tab instead of
// pushing a second Servers screen inside Home's navigation stack.

import Foundation
import Combine

public final class TabRouter: ObservableObject {
    public static let shared = TabRouter()

    @Published public var selectedTab: Int = 0

    /// (1.0.5-beta53 iOS, Android beta52 LocalCapsuleExpanded) True
    /// while the floating capsule menu is open. Any tab change closes it.
    @Published public var capsuleExpanded: Bool = false

    private init() {}
}
